package org.eclipse.csi.pia.project;

import static org.eclipse.csi.pia.project.Yaml.list;
import static org.eclipse.csi.pia.project.Yaml.map;
import static org.eclipse.csi.pia.project.Yaml.value;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.eclipse.csi.pia.project.Examples.Kind;
import org.eclipse.csi.pia.project.Examples.Platform;
import org.eclipse.csi.pia.project.Examples.Step;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/**
 * The rules J1 to J12 of publication-job.md and the settings under "Rules for each platform", for each example.
 *
 * <p>The failure cases: J1 is 001-FC-01, J5 is 001-FC-02, J2, J5 and J9 together are 001-FC-04, "after" is 001-FC-05,
 * J7 is 001-FC-08, and "order" is SEC-021b.
 */
class PublicationJobRulesTest {
    private static final Pattern PINNED_ACTION = Pattern.compile("[\\w-]+/[\\w./-]+@[0-9a-f]{40}");
    private static final Pattern PINNED_IMAGE = Pattern.compile("[\\w./:-]+@sha256:[0-9a-f]{64}");
    private static final Pattern VERSION = Pattern.compile("pia-maven-plugin:\\d+(\\.\\d+)+(-[\\w.]+)?:");

    /** The call of Maven is the same on every platform. */
    private static final String CALL = "mvn --batch-mode --settings .mvn/publish-settings.xml"
            + " --global-settings .mvn/publish-settings.xml \"-Dmaven.repo.local=WORK/repository\"%s"
            + " org.eclipse.csi:pia-maven-plugin:VERSION:publish-sbom";

    @ParameterizedTest
    @EnumSource
    void theExampleFollowsTheRules(Platform platform) {
        assertEquals(List.of(), problems(platform, platform.example(), false));
    }

    @ParameterizedTest
    @EnumSource
    void theStepForTheDedicatedPomFollowsThem(Platform platform) {
        String text = Examples.withDedicatedPom(platform);
        // The condition stands in a block of its own on the page.
        String condition = switch (platform) {
            case GITHUB_ACTIONS -> "if: github.ref_protected && github.ref_type == 'tag'";
            case GITLAB_CI -> """
                            rules:
                              - if: $CI_PIPELINE_SOURCE == "pipeline"
                                when: never
                              - if: $CI_COMMIT_REF_PROTECTED == "true" && $CI_COMMIT_TAG
                            """;
            case JENKINS -> """
                            when {
                              beforeAgent true
                              buildingTag()
                            }
                            """;
            case OTHER -> "The job then runs only for a protected tag";
        };

        assertEquals(List.of(), problems(platform, text, true));
        assertTrue(platform.page().contains(condition), condition);
    }

    /** The optional test is the same job for another installation. Only maintainers start it. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            ''                        | ''                                  | ''
            workflow_dispatch         | push                                | J8
            environment: pia-test     | environment: pia                    | 001-FC-10
            PIA_AUDIENCE: pia-test.example.org | PIA_AUDIENCE: pia.example.org | 001-FC-10
            needs: build              | needs: []                           | after
            """)
    void theTestAgainstARealServerFollowsThem(String right, String wrong, String rule) {
        String text = harm(Examples.example("end-to-end.yml"), right, wrong);
        List<String> problems = new ArrayList<>();
        checkCommands(problems, Platform.GITHUB_ACTIONS, text, false);
        checkGitHubJobs(problems, Yaml.parse(text), "build", "github.ref_protected", "**");
        require(
                problems,
                Map.of("workflow_dispatch", "").equals(Yaml.parse(text).get("on")),
                "J8: the triggers");
        // The token for a test server is worth nothing at another installation.
        Object job = value(map(Yaml.parse(text), "jobs"), "publish-sbom");
        Map<String, Object> variables =
                map(list(job, "steps").get(list(job, "steps").size() - 1), "env");
        require(
                problems,
                value(job, "environment").equals("pia-test")
                        && variables.equals(Map.of(
                                "PIA_ENDPOINT", "https://pia-test.example.org",
                                "PIA_AUDIENCE", "pia-test.example.org")),
                "001-FC-10: the test server has no audience of its own");

        assertRule(rule, problems);
    }

    /** publication-job.md, "The later jobs for a staged release". */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            ''                           | ''                          | ''
            workflow_dispatch            | push                        | J8
            github.ref_protected &&      | always() &&                 | J8
            needs: released-sboms        | needs: []                   | after
            '    permissions:\\n      contents: read' | '    permissions:\\n      id-token: write' | J9
            '--global-settings "$GITHUB_WORKSPACE/.mvn/staged-settings.xml"' | --errors | staged: the settings
            .mvn/staged-settings.xml     | .mvn/publish-settings.xml   | staged: the settings
            $RUNNER_TEMP/repository      | $HOME/.m2/repository        | staged: the repository
            'cd "$RUNNER_TEMP/released"' | 'cd "$GITHUB_WORKSPACE"'    | staged: the folder
            'mkdir "'                    | 'mkdir -p "'                | staged: the folder
            maven-dependency-plugin:3.   | maven-dependency-plugin:LATEST.3. | staged: the goal
            copy_sbom my-api api         | 'copy_sbom my-api api || true' | staged: a copy can fail
            path: ${{ runner.temp }}/released/ | path: core/            | J3
            """)
    void theWorkflowForAStagedReleaseFollowsThem(String right, String wrong, String rule) {
        String text = harmFirst(Examples.example("staged-release.yml"), right, wrong);
        List<String> problems = new ArrayList<>();
        checkCommands(problems, Platform.GITHUB_ACTIONS, text, false);
        Map<String, Object> workflow = Yaml.parse(text);
        checkGitHubJobs(
                problems,
                workflow,
                "released-sboms",
                "github.ref_protected && github.ref_type == 'tag'",
                "${{ runner.temp }}/released/**");
        require(problems, Map.of("workflow_dispatch", "").equals(workflow.get("on")), "J8: the triggers");
        checkCopies(problems, value(map(workflow, "jobs"), "released-sboms"), text);

        assertRule(rule, problems);
    }

    private static void checkCopies(List<String> problems, Object job, String text) {
        require(problems, value(job, "cache-mode").equals("none"), "J5: cache-mode");
        List<String> commands = Examples.stagedSteps(text).stream()
                .filter(step -> step.kind() == Kind.COMMANDS)
                .flatMap(step -> step.commands().replaceAll("\\\\\n\\s*", "").lines())
                .map(String::strip)
                .toList();
        String call = commands.stream()
                .filter(line -> line.startsWith("mvn "))
                .findFirst()
                .orElse("");
        String settings = "settings \"$GITHUB_WORKSPACE/.mvn/staged-settings.xml\" ";
        require(
                problems,
                call.contains(" --" + settings) && call.contains(" --global-" + settings),
                "staged: the settings");
        require(
                problems,
                call.contains(" \"-Dmaven.repo.local=$RUNNER_TEMP/repository\" "),
                "staged: the repository of the user");
        require(
                problems,
                call.matches(".* org\\.apache\\.maven\\.plugins:maven-dependency-plugin:\\d+(\\.\\d+)+:copy .*"),
                "staged: the goal has no fixed version");
        require(
                problems,
                commands.subList(0, 2)
                                .equals(List.of("mkdir \"$RUNNER_TEMP/released\"", "cd \"$RUNNER_TEMP/released\""))
                        && commands.stream()
                                        .filter(line -> line.matches("cd .*"))
                                        .count()
                                == 1,
                "staged: the folder is not a new one");
        List<String> copies =
                commands.stream().filter(line -> line.startsWith("copy_sbom ")).toList();
        require(
                problems,
                copies.size() > 1 && copies.stream().allMatch(line -> line.matches("copy_sbom [\\w-]+ [\\w./-]+")),
                "staged: a copy can fail without stopping the job");
    }

    /** publication-job.md, "Where Maven downloads from". */
    @Test
    void theSettingsAskOnlyTheAllowedRepositories() throws Exception {
        String central = "https://repo.maven.apache.org/maven2";
        for (String file : List.of("publish/.mvn/publish-settings.xml", "staged-settings.xml")) {
            assertEquals(List.of("*"), settings(file, "mirrorOf"), file);
            assertEquals(List.of(central), settings(file, "url"), file);
            assertEquals(List.of(), settings(file, "profile"), file);
        }

        String company = "company/publish-settings.xml";
        assertEquals(List.of("*,!company"), settings(company, "mirrorOf"));
        assertEquals(
                List.of(central, "https://maven.example.org/releases", "https://maven.example.org/releases"),
                settings(company, "url"));
        // The mirror, the profile, and its repository for libraries and for extensions
        assertEquals(List.of("maven-central-only", "company", "company", "company"), settings(company, "id"));
        assertEquals(List.of("company"), settings(company, "activeProfile"));
        assertEquals(List.of(), settings(company, "activation"));
        assertEquals(List.of("true"), settings(company, "aether.remoteRepositoryFilter.groupId"));
        assertEquals(List.of("${user.dir}/.mvn"), settings(company, "aether.remoteRepositoryFilter.groupId.basedir"));
    }

    @Test
    void theGroupFilterNamesTheGroupsAndExcludesThePlugin() {
        assertEquals(
                List.of("org.example", "!org.eclipse.csi"),
                Examples.example("company/groupId-company.txt").lines().toList());
        assertTrue(Examples.page("security.md").contains("cat .mvn/groupId-company.txt\n"));
    }

    private static final String GITHUB_PACKAGES = "github-packages/publish-settings.xml";

    /** SEC-007a and SEC-007b. The samples with these numbers show what each setting prevents. */
    @Test
    void theSettingsForGitHubPackagesFollowTheRules() throws Exception {
        assertEquals(List.of(), problemsWithGitHubPackages(Examples.example(GITHUB_PACKAGES)));
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            *,!github                              | *,!github,!other              | the mirror leaves out something else
            *,!github                              | central                       | the mirror leaves out something else
            ${env.GITHUB_TOKEN}                    | invented-password             | the login is not that of the job
            ${env.GITHUB_ACTOR}                    | somebody                      | the login is not that of the job
            <activeProfile>github<                 | <activeProfile>other<         | the profile is not active by its name
            <id>central</id>                       | <id>first</id>                | Maven Central does not stand before GitHub Packages
            https://maven.pkg.github.com/          | http://maven.pkg.github.com/  | Maven Central does not stand before GitHub Packages
            <pluginRepositories>                   | <repositories><repository><id>github</id></repository></repositories><pluginRepositories> | the libraries of the project come from there too
            groupId>true<                          | groupId>false<                | aether.remoteRepositoryFilter.groupId
            groupId.basedir>${user.dir}/.mvn<      | groupId.basedir>.mvn<         | aether.remoteRepositoryFilter.groupId.basedir
            trustedChecksums>true<                 | trustedChecksums>false<       | aether.artifactResolver.postProcessor.trustedChecksums
            failIfMissing>true<                    | failIfMissing>false<          | aether.artifactResolver.postProcessor.trustedChecksums.failIfMissing
            summaryFile>true<                      | summaryFile>false<            | aether.trustedChecksumsSource.summaryFile
            originAware>false<                     | originAware>true<             | aether.trustedChecksumsSource.summaryFile.originAware
            summaryFile.basedir>${user.dir}/.mvn<  | summaryFile.basedir>.mvn<     | aether.trustedChecksumsSource.summaryFile.basedir
            """)
    void refusesOtherSettingsForGitHubPackages(String right, String wrong, String problem) throws Exception {
        String text = Examples.example(GITHUB_PACKAGES);

        assertEquals(List.of(problem), problemsWithGitHubPackages(harmFirst(text, right, wrong)));
    }

    /** FR-033: GitHub Packages supplies only what Maven Central does not have. */
    @Test
    void refusesGitHubPackagesBeforeMavenCentral() throws Exception {
        String text = Examples.example(GITHUB_PACKAGES);
        int first = text.indexOf("        <pluginRepository>");
        int second = text.indexOf("        <pluginRepository>", first + 1);
        int end = text.indexOf("      </pluginRepositories>");
        String wrong = text.substring(0, first)
                + text.substring(second, end)
                + text.substring(first, second)
                + text.substring(end);

        assertEquals(List.of("Maven Central does not stand before GitHub Packages"), problemsWithGitHubPackages(wrong));
    }

    private static List<String> problemsWithGitHubPackages(String text) throws Exception {
        String central = "https://repo.maven.apache.org/maven2";
        List<String> problems = new ArrayList<>();
        require(problems, texts(text, "mirrorOf").equals(List.of("*,!github")), "the mirror leaves out something else");
        require(
                problems,
                texts(text, "username").equals(List.of("${env.GITHUB_ACTOR}"))
                        && texts(text, "password").equals(List.of("${env.GITHUB_TOKEN}")),
                "the login is not that of the job");
        require(
                problems,
                texts(text, "activeProfile").equals(List.of("github"))
                        && texts(text, "activation").isEmpty(),
                "the profile is not active by its name");
        // The mirror, the login, the profile, and its two repositories
        List<String> addresses = texts(text, "url");
        require(
                problems,
                texts(text, "pluginRepository").size() == 2
                        && texts(text, "id").stream()
                                .filter(id -> !id.equals("maven-central-only"))
                                .skip(texts(text, "repository").size())
                                .toList()
                                .equals(List.of("github", "github", "central", "github"))
                        && addresses.size() == 3
                        && addresses.subList(0, 2).equals(List.of(central, central))
                        && addresses.get(2).startsWith("https://maven.pkg.github.com/"),
                "Maven Central does not stand before GitHub Packages");
        require(problems, texts(text, "repository").isEmpty(), "the libraries of the project come from there too");
        String folder = "${user.dir}/.mvn";
        Map<String, String> properties = Map.of(
                "aether.remoteRepositoryFilter.groupId", "true",
                "aether.remoteRepositoryFilter.groupId.basedir", folder,
                "aether.artifactResolver.postProcessor.trustedChecksums", "true",
                "aether.artifactResolver.postProcessor.trustedChecksums.failIfMissing", "true",
                "aether.trustedChecksumsSource.summaryFile", "true",
                "aether.trustedChecksumsSource.summaryFile.originAware", "false",
                "aether.trustedChecksumsSource.summaryFile.basedir", folder);
        for (Map.Entry<String, String> property : properties.entrySet()) {
            require(problems, texts(text, property.getKey()).equals(List.of(property.getValue())), property.getKey());
        }
        return problems;
    }

    /** Whoever copies the list without its first step gets a job that stops. */
    @Test
    void theFilesForGitHubPackagesAllowOnlyThePlugin() {
        assertEquals("org.eclipse.csi\n", Examples.example("github-packages/groupId-github.txt"));

        String plugin = "org/eclipse/csi/pia-maven-plugin/VERSION/pia-maven-plugin-VERSION"
                .replace("VERSION", Examples.pluginVersion());
        String help = "org.apache.maven.plugins:maven-help-plugin:";
        Matcher version =
                Pattern.compile(Pattern.quote(help) + "([\\d.]+):help").matcher(Examples.page("security.md"));
        assertTrue(version.find());
        List<String[]> lines = Examples.example("github-packages/checksums.sha1")
                .lines()
                .map(line -> line.split("  ", 2))
                .toList();
        assertEquals(
                List.of(
                        plugin + ".jar",
                        plugin + ".pom",
                        "org/apache/maven/plugins/maven-help-plugin/VERSION/maven-help-plugin-VERSION.jar"
                                .replace("VERSION", version.group(1))),
                lines.stream().map(line -> line[1]).toList());
        assertEquals("0".repeat(40), lines.get(2)[0]);
        assertTrue(lines.stream().limit(2).noneMatch(line -> line[0].matches("[0-9a-f]{40}")));
    }

    /** The texts of all elements with this name. */
    private static List<String> settings(String file, String name) throws Exception {
        return texts(Examples.example(file), name);
    }

    private static List<String> texts(String settings, String name) throws Exception {
        NodeList found = DocumentBuilderFactory.newDefaultInstance()
                .newDocumentBuilder()
                .parse(new InputSource(new StringReader(settings)))
                .getElementsByTagName(name);
        return IntStream.range(0, found.getLength())
                .mapToObj(i -> found.item(i).getTextContent().strip())
                .toList();
    }

    private static List<String> problems(Platform platform, String text, boolean dedicated) {
        List<String> problems = new ArrayList<>();
        try {
            checkCommands(problems, platform, text, dedicated);
            switch (platform) {
                case GITHUB_ACTIONS -> {
                    Map<String, Object> workflow = Yaml.parse(text);
                    checkGitHubJobs(problems, workflow, "build", "github.ref_protected", "**");
                    checkGitHubBranches(problems, workflow);
                }
                case GITLAB_CI -> checkGitLab(problems, Yaml.parse(text));
                case JENKINS -> checkJenkins(problems, text);
                case OTHER -> checkOther(problems, text);
            }
        } catch (IllegalArgumentException e) {
            problems.add(e.getMessage());
        }
        return problems;
    }

    /** What the commands of every publication job have in common. */
    private static void checkCommands(List<String> problems, Platform platform, String text, boolean dedicated) {
        String work = switch (platform) {
            case GITHUB_ACTIONS -> "$RUNNER_TEMP";
            case GITLAB_CI, OTHER -> "$work";
            case JENKINS -> "$WORKSPACE";
        };
        String tag = switch (platform) {
            case GITHUB_ACTIONS -> "${GITHUB_REF_NAME#v}";
            case GITLAB_CI -> "${CI_COMMIT_TAG#v}";
            case JENKINS -> "${TAG_NAME#v}";
            case OTHER -> "$version";
        };
        String options = (platform == Platform.OTHER ? " \"-Dpia.tokenSource=file:WORK/token\"" : "")
                + (dedicated ? " \"-Dpia.productVersion=" + tag + "\"" : "");
        List<Step> steps = Examples.steps(platform, text);
        List<String> commands = steps.stream()
                .filter(step -> step.kind() == Kind.COMMANDS)
                .flatMap(step -> step.commands().replaceAll("\\\\\n\\s*", "").lines())
                .map(String::strip)
                .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                .toList();
        String all = String.join("\n", commands);
        List<String> calls = commands.stream()
                .filter(line -> line.matches("(.*[^\\w-])?mvn\\b.*"))
                .toList();

        require(problems, !all.matches("(?s).*\\bgit\\b.*"), "J4: a git command");
        require(problems, steps.get(0).kind() != Kind.FILES, "J3: the files of the build job come first");
        require(
                problems,
                calls.size() == 1 && calls.get(0).equals(commands.get(commands.size() - 1)),
                "J7: Maven is not called exactly once, at the end");
        if (calls.size() == 1) {
            String call = calls.get(0);
            Matcher version = VERSION.matcher(call);
            require(problems, version.find(), "J7: no fixed version");
            require(problems, call.contains("maven.repo.local=" + work + "/repository\""), "J5: no new repository");
            require(
                    problems,
                    call.contains(" --settings .mvn/publish-settings.xml ")
                            && call.contains(" --global-settings .mvn/publish-settings.xml "),
                    "J12: not the settings of the commit");
            require(
                    problems,
                    VERSION.matcher(call.replace(work, "WORK"))
                            .replaceAll("pia-maven-plugin:VERSION:")
                            .equals(CALL.formatted(options)),
                    "J7: another call than the documented one: " + call);
        }
        // Each command stands on a line of its own. Only the check of the number on GitLab CI has several in one.
        require(
                problems,
                commands.stream().noneMatch(line -> line.contains("&&") || line.contains("||")),
                "J11: a chain of commands");
        require(
                problems,
                commands.stream()
                                .filter(line -> line.matches("find \\. -type f -path '\\*/target/bom\\.json'"
                                        + " -exec cp --parents -t \\S+ \\{} \\+"))
                                .count()
                        == 1,
                "J11: not the documented copy command");
        String place = steps.get(steps.size() - 1).folder();
        String folder = switch (platform) {
            case GITHUB_ACTIONS -> dedicated ? "cd publish\nmvn" : "mvn";
            case GITLAB_CI -> dedicated ? "cd \"$CI_PROJECT_DIR/publish\"\nmvn" : "cd \"$CI_PROJECT_DIR\"\nmvn";
            case JENKINS -> "mvn";
            case OTHER -> dedicated ? "cd \"$checkout/publish\"\nget-id-token" : "cd \"$checkout\"\nget-id-token";
        };
        require(
                problems,
                all.contains(folder)
                        && (platform != Platform.JENKINS
                                || place.equals("workspace/checkout" + (dedicated ? "/publish" : ""))),
                "J3: Maven starts in another folder");
    }

    private static void checkGitHubBranches(List<String> problems, Map<String, Object> workflow) {
        require(
                problems,
                map(workflow, "on")
                        .equals(Map.of(
                                "push", Map.of("branches", List.of("main", "release/**"), "tags", List.of("v*")))),
                "J8: the triggers");
    }

    /**
     * @param first the job that hands over the SBOMs
     * @param condition the one of the publication job
     * @param folder where the first job has the SBOMs
     */
    private static void checkGitHubJobs(
            List<String> problems, Map<String, Object> workflow, String first, String condition, String folder) {
        Map<String, Object> jobs = map(workflow, "jobs");
        Object job = value(jobs, "publish-sbom");
        require(problems, value(job, "needs").equals(first), "after: it does not wait for the first job");
        require(problems, value(job, "if").equals(condition), "J8: the condition");
        require(
                problems,
                value(job, "runs-on").toString().startsWith("ubuntu-")
                        && value(job, "container").equals("")
                        && value(job, "services").equals(""),
                "J1: not a new machine");
        require(problems, value(job, "cache-mode").equals("none"), "J5: cache-mode");
        require(problems, value(job, "timeout-minutes").toString().matches("\\d+"), "J10: no time limit");
        require(problems, !value(job, "environment").equals(""), "J8: no environment");
        require(problems, Map.of().equals(workflow.get("permissions")), "J9: rights for every job");
        require(
                problems,
                map(job, "permissions").equals(Map.of("contents", "read", "id-token", "write")),
                "J9: the rights of the publication job");
        require(
                problems,
                map(value(jobs, first), "permissions").equals(Map.of("contents", "read")),
                "J9: the rights of the first job");
        require(problems, !job.toString().contains("needs."), "J6: a value of the build job");
        require(
                problems,
                value(map(workflow, "concurrency"), "queue").equals("max")
                        && value(map(workflow, "concurrency"), "group")
                                .toString()
                                .endsWith("-${{ github.ref }}")
                        && value(map(workflow, "concurrency"), "cancel-in-progress")
                                .equals(""),
                "order: the runs of one branch do not follow each other");
        for (Object each : jobs.values()) {
            for (Object step : list(each, "steps")) {
                String action = value(step, "uses").toString();
                Map<String, Object> with = map(step, "with");
                require(
                        problems,
                        action.isEmpty() || PINNED_ACTION.matcher(action).matches(),
                        "J10: not pinned: " + action);
                require(
                        problems,
                        !action.startsWith("actions/checkout@")
                                || value(with, "persist-credentials").equals("false"),
                        "J2: Git credentials stay in the checkout");
                require(problems, value(with, "cache").equals(""), "J5: a cache for Maven");
                require(
                        problems,
                        !action.startsWith("actions/download-artifact@")
                                || with.equals(Map.of("name", "sboms", "path", "${{ runner.temp }}/files")),
                        "J3: the files of the build job reach the checkout");
                require(
                        problems,
                        !action.startsWith("actions/upload-artifact@")
                                || with.equals(Map.of(
                                        "name", "sboms",
                                        "path", folder + "/target/bom.json",
                                        "if-no-files-found", "error")),
                        "J3: the build job hands over other files");
                require(problems, !value(step, "run").toString().contains("${{"), "a command contains an expression");
            }
        }
    }

    private static void checkGitLab(List<String> problems, Map<String, Object> pipeline) {
        Object build = value(pipeline, "build");
        Object job = value(pipeline, "publish-sbom");
        String protectedRef = "$CI_COMMIT_REF_PROTECTED == \"true\" && ";
        require(
                problems,
                value(job, "needs").equals(List.of(Map.of("job", "build", "artifacts", "false"))),
                "after: needs is not the build job without its files (J6, SEC-004a)");
        require(
                problems,
                value(job, "inherit").equals(Map.of("default", "false", "variables", "false")),
                "J6: a global setting applies to the job (SEC-003a)");
        require(
                problems,
                value(job, "rules")
                        .equals(List.of(
                                Map.of("if", "$CI_PIPELINE_SOURCE == \"pipeline\"", "when", "never"),
                                Map.of("if", protectedRef + "$CI_COMMIT_BRANCH == $CI_DEFAULT_BRANCH"),
                                Map.of("if", protectedRef + "$CI_COMMIT_BRANCH =~ /^release\\//"),
                                Map.of("if", protectedRef + "$CI_COMMIT_TAG"))),
                "J8: the rules");
        require(problems, !list(job, "tags").isEmpty(), "J1: no tags for the runner");
        require(problems, List.of().equals(value(job, "cache")), "J5: a cache");
        require(problems, value(job, "timeout").equals("10 minutes"), "J10: no time limit");
        require(problems, value(job, "variables").equals(Map.of("GIT_STRATEGY", "clone")), "J2: no new checkout");
        for (Object each : List.of(build, job)) {
            require(
                    problems,
                    PINNED_IMAGE.matcher(value(each, "image").toString()).matches(),
                    "J10: the image has no digest");
        }
        require(
                problems,
                value(job, "id_tokens").equals(Map.of("PIA_ID_TOKEN", Map.of("aud", "pia.example.org"))),
                "J9: no token for PIA");
        require(problems, pipeline.toString().split("id_tokens", -1).length == 2, "J9: another job gets a token");
        require(
                problems,
                value(job, "resource_group").equals("pia/$CI_COMMIT_REF_SLUG")
                        && value(job, "environment").equals("pia/$CI_COMMIT_REF_SLUG"),
                "order: the runs of one branch do not follow each other");
        require(
                problems,
                map(build, "artifacts").equals(Map.of("paths", List.of("**/target/bom.json"))),
                "J3: the build job hands over other files");
        String commands = String.join(
                "\n", list(job, "script").stream().map(Object::toString).toList());
        require(
                problems,
                commands.lines().noneMatch(line -> line.contains("curl ") && !line.contains("curl --fail ")),
                "a failed request does not stop the job");
        require(problems, !commands.contains("--location"), "the job token follows a redirect");
        require(
                problems,
                commands.contains("$CI_JOB_TOKEN") && !commands.contains("PRIVATE-TOKEN"),
                "J2: an access token");
        require(problems, value(build, "parallel").equals(""), "the build job has a number in its name");
    }

    private static void checkJenkins(List<String> problems, String text) {
        int stage = text.indexOf("stage('Publish the SBOMs')");
        String build = text.substring(0, stage).replaceAll("\\s+", " ");
        String publication = text.substring(stage).replaceAll("\\s*//.*", "").replaceAll("\\s+", " ");
        List<Step> steps = Examples.steps(Platform.JENKINS, text);
        require(problems, build.contains("pipeline { agent none "), "J1: one agent for all stages");
        require(
                problems,
                build.contains("agent { label 'build' }") && publication.contains("agent { label 'publish' }"),
                "J1: no agent of its own");
        require(problems, publication.contains("skipDefaultCheckout()"), "J3: a checkout above the folders");
        require(
                problems,
                publication.contains("when { beforeAgent true"
                                + " anyOf { branch 'main'; branch 'release/*'; buildingTag() } }")
                        || publication.contains("when { beforeAgent true buildingTag() }"),
                "J8: the condition");
        require(problems, publication.contains("timeout(time: 10, unit: 'MINUTES')"), "J10: no time limit");
        require(
                problems,
                steps.get(0).equals(Step.of(Kind.CLEAN, "workspace")),
                "J5: files of an older run remain in the workspace");
        require(
                problems,
                steps.stream()
                                .filter(step -> step.kind() == Kind.FILES)
                                .toList()
                                .equals(List.of(Step.of(Kind.FILES, "workspace/files")))
                        && steps.stream()
                                .filter(step -> step.kind() == Kind.CHECKOUT)
                                .toList()
                                .equals(List.of(Step.of(Kind.CHECKOUT, "workspace/checkout"))),
                "J3: the files of the build job reach the checkout");
        require(problems, build.contains("stash name: 'sboms', includes: '**/target/bom.json'"), "J3: other files");
        require(
                problems,
                !build.contains("withCredentials")
                        && steps.stream().filter(Step::token).count() == 1
                        && steps.get(steps.size() - 1).token(),
                "J9: not only the call of Maven gets the token");
        require(
                problems,
                !text.contains("sh \"") && !text.contains("\"\"\""),
                "J9: the token reaches the command line");
        require(
                problems,
                build.contains("disableConcurrentBuilds()"),
                "order: the runs of one branch do not follow each other");
        // Without a condition of its own, a stage runs only if the one before it has succeeded.
        require(problems, !text.matches("(?s).*\\b(catchError|parallel|post)\\b.*"), "after: a failed build goes on");
    }

    private static void checkOther(List<String> problems, String text) {
        List<String> lines = text.lines()
                .map(line -> line.replaceFirst("^#.*", "").strip())
                .filter(line -> !line.isEmpty())
                .toList();
        require(problems, lines.get(0).equals("set -eu"), "J11: the shell goes on after a failed command");
        require(
                problems,
                lines.subList(1, 4)
                        .equals(List.of(
                                "work=$(mktemp -d)", "trap 'rm -rf \"$work\"' EXIT", "trap 'exit 1' HUP INT TERM")),
                "J9: the token can stay behind");
        int call = lines.indexOf("mvn --batch-mode \\");
        require(
                problems,
                call > 0 && lines.get(call - 1).equals("get-id-token --audience pia.example.org > \"$work/token\""),
                "J9: the token is not obtained directly before the call");
        String page = Platform.OTHER.page();
        for (String rule : List.of(
                "It starts only after the build job has succeeded, and runs on a new machine or in a new",
                "It runs only for the main branch, the release branches and the tags, never for a pull request.",
                "Only this job can get an identity token.",
                "It takes over no cache and no variable from the build job.")) {
            require(problems, page.contains(rule), "the page does not say: " + rule);
        }
    }

    @ParameterizedTest(name = "{0}: {1} -> {2}")
    @CsvSource(delimiter = '|', textBlock = """
            GITHUB_ACTIONS | needs: build | name-2: b | after
            GITHUB_ACTIONS | if: github.ref_protected | if: always() | J8
            GITHUB_ACTIONS | if: github.ref_protected | name-2: b | J8
            GITHUB_ACTIONS | '  push:' | '  pull_request:\\n  push:' | J8
            GITHUB_ACTIONS | '  push:' | '  workflow_run:\\n  push:' | J8
            GITHUB_ACTIONS | '"release/**"' | '"**"' | J8
            GITHUB_ACTIONS | environment: pia | name-2: b | J8
            GITHUB_ACTIONS | cache-mode: none | name-2: b | J5
            GITHUB_ACTIONS | '          java-version: 21' | '          java-version: 21\\n          cache: maven' | J5
            GITHUB_ACTIONS | "-Dmaven.repo.local=$RUNNER_TEMP/repository" | --batch-mode | J5
            GITHUB_ACTIONS | $RUNNER_TEMP/repository | $HOME/.m2/repository | J5
            GITHUB_ACTIONS | 'environment: pia\\n' | 'environment: pia\\n    container: maven:3\\n' | J1
            GITHUB_ACTIONS | 'environment: pia\\n    permissions:\\n      contents: read' | 'environment: pia\\n    permissions:\\n      contents: write' | J9
            GITHUB_ACTIONS | permissions: {} | 'permissions:\\n  id-token: write' | J9
            GITHUB_ACTIONS | persist-credentials: false | ref: main | J2
            GITHUB_ACTIONS | path: ${{ runner.temp }}/files | path: files | J3
            GITHUB_ACTIONS | '"**/target/bom.json"' | '"**/target/**"' | J3
            GITHUB_ACTIONS | pia-maven-plugin:1.0.0: | 'pia-maven-plugin:' | J7
            GITHUB_ACTIONS | pia-maven-plugin:1.0.0: | pia-maven-plugin:LATEST: | J7
            GITHUB_ACTIONS | '            org.eclipse.csi' | '            verify org.eclipse.csi' | J7
            GITHUB_ACTIONS | '            --settings' | '            -q --settings' | J7
            GITHUB_ACTIONS | '            --settings' | '            --file=publish/pom.xml --settings' | J7
            GITHUB_ACTIONS | --global-settings .mvn/publish-settings.xml | --errors | J12
            GITHUB_ACTIONS | {} + | '{} \\\\;' | J11
            GITHUB_ACTIONS | 'files"\\n' | 'files" && git status\\n' | J4
            GITHUB_ACTIONS | @9000827ccba6bdab643e8b6fd33ac0654aef8333 | @v8 | J10
            GITHUB_ACTIONS | timeout-minutes: 10 | name-2: b | J10
            GITHUB_ACTIONS | queue: max | cancel-in-progress: true | order
            GITHUB_ACTIONS | 'environment: pia\\n' | 'environment: pia\\n    env:\\n      MAVEN_ARGS: ${{ needs.build.outputs.a }}\\n' | J6
            GITLAB_CI | '      artifacts: false\\n' | '' | after
            GITLAB_CI | 'default: false' | 'default: true' | J6
            GITLAB_CI | 'variables: false' | 'variables: true' | J6
            GITLAB_CI | 'when: never' | 'when: always' | J8
            GITLAB_CI | '$CI_COMMIT_REF_PROTECTED == "true" && $CI_COMMIT_TAG' | $CI_COMMIT_TAG | J8
            GITLAB_CI | 'tags: [docker]' | 'retry: 1' | J1
            GITLAB_CI | 'cache: []' | 'retry: 1' | J5
            GITLAB_CI | $work/repository | $CI_PROJECT_DIR/.m2 | J5
            GITLAB_CI | 'timeout: 10 minutes' | 'timeout: 1 day' | J10
            GITLAB_CI | @sha256:99e61abcff91a9b1333463bd8451fb18495d6eba9250ac66a338b518f8278320 | '' | J10
            GITLAB_CI | 'GIT_STRATEGY: clone' | 'GIT_STRATEGY: fetch' | J2
            GITLAB_CI | 'stages: [build, publish]' | 'default:\\n  id_tokens:\\n    PIA_ID_TOKEN:\\n      aud: a' | J9
            GITLAB_CI | 'resource_group: pia/' | 'resource_group: pia-' | order
            GITLAB_CI | '- "**/target/bom.json"' | '- "**/target/"' | J3
            GITLAB_CI | 'cd "$CI_PROJECT_DIR"' | 'cd "$work/files"' | J3
            GITLAB_CI | pia-maven-plugin:1.0.0: | 'pia-maven-plugin:' | J7
            JENKINS | agent none | agent any | J1
            JENKINS | label 'publish' | label 'build' | J1
            JENKINS | '        deleteDir()\\n' | '' | J5
            JENKINS | $WORKSPACE/repository | $HOME/.m2 | J5
            JENKINS | buildingTag() | changeRequest() | J8
            JENKINS | beforeAgent true | 'beforeAgent true; not { tag }' | J8
            JENKINS | dir('files') | dir('checkout') | J3
            JENKINS | skipDefaultCheckout() | retry(2) | J3
            JENKINS | 'includes: ''**/target/bom.json''' | 'includes: ''**''' | J3
            JENKINS | disableConcurrentBuilds() | timestamps() | order
            JENKINS | 'sh ''mvn --batch-mode verify''' | 'catchError { sh ''mvn verify'' }' | after
            JENKINS | 'sh ''mvn --batch-mode verify''' | 'sh "mvn verify"' | J9
            JENKINS | pia-maven-plugin:1.0.0: | 'pia-maven-plugin:' | J7
            OTHER | set -eu | set -u | J11
            OTHER | ' EXIT\\n' | ' EXIT HUP INT TERM\\n' | J9
            OTHER | '"$work/token"\\n' | '"$work/token"\\nsleep 1\\n' | J9
            OTHER | $work/repository | $HOME/.m2 | J5
            OTHER | 'cd "$checkout"' | 'cd "$files"' | J3
            OTHER | pia-maven-plugin:1.0.0: | 'pia-maven-plugin:' | J7
            """)
    void refusesAnExampleThatBreaksARule(Platform platform, String right, String wrong, String rule) {
        assertRule(rule, problems(platform, harm(platform.example(), right, wrong), false));
    }

    private static void assertRule(String rule, List<String> problems) {
        assertEquals(rule.isEmpty(), problems.isEmpty(), problems::toString);
        assertTrue(
                rule.isEmpty() || problems.stream().anyMatch(problem -> problem.startsWith(rule)), problems::toString);
    }

    private static void require(List<String> problems, boolean condition, String problem) {
        if (!condition) {
            problems.add(problem);
        }
    }

    /** Replaces the first place in which the right text stands. */
    private static String harmFirst(String text, String right, String wrong) {
        String unescaped = right.replace("\\n", "\n");
        assertTrue(text.contains(unescaped), right);
        return text.replaceFirst(Pattern.quote(unescaped), Matcher.quoteReplacement(wrong.replace("\\n", "\n")));
    }

    /** Replaces the last place in which the right text stands, because the publication job is the last one. */
    private static String harm(String text, String right, String wrong) {
        String unescaped = right.replace("\\n", "\n");
        int start = text.lastIndexOf(unescaped);
        assertTrue(start >= 0, right);
        return text.substring(0, start)
                + wrong.replace("\\n", "\n").replace("\\\\", "\\")
                + text.substring(start + unescaped.length());
    }
}
