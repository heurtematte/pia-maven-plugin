package org.eclipse.csi.pia.project;

import static java.util.Map.entry;
import static org.eclipse.csi.pia.project.Yaml.list;
import static org.eclipse.csi.pia.project.Yaml.map;
import static org.eclipse.csi.pia.project.Yaml.texts;
import static org.eclipse.csi.pia.project.Yaml.value;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The rules for {@code release.yml}: ci-and-release.md, "The release workflow" and "Tests". They come on top of those
 * for every workflow. The tests of the scripts in {@code .github/release/tests} show what the steps do.
 */
class ReleaseWorkflowRulesTest {
    private static final Path FILE = Path.of(".github/workflows/release.yml");
    private static final Path SCRIPT = Path.of(".github/release/central.sh");

    private static final String IS_NEW = "${{ env.PLAN == 'new' }}";
    private static final String UPLOAD = "Maven Central, upload and validate";

    private static final Set<String> KEY = Set.of("GPG_PRIVATE_KEY", "GPG_PASSPHRASE");
    private static final Set<String> TOKEN =
            Set.of("CENTRAL_SONATYPE_TOKEN_USERNAME", "CENTRAL_SONATYPE_TOKEN_PASSWORD");

    /** The rights of each job. */
    private static final Map<String, Map<String, String>> RIGHTS = Map.of(
            "check", Map.of("contents", "read", "pull-requests", "read", "actions", "read", "packages", "read"),
            "build", Map.of("contents", "read"),
            "verify", Map.of("contents", "read"),
            "release", Map.of("contents", "read", "actions", "read", "packages", "read"),
            "record", Map.of("contents", "write"),
            "packages", Map.of("contents", "read", "packages", "write"));

    /** The jobs that each job waits for. */
    private static final Map<String, Object> NEEDS = Map.of(
            "check", "",
            "build", "check",
            "verify", List.of("check", "build"),
            "release", List.of("check", "build", "verify"),
            "record", List.of("check", "release"),
            "packages", List.of("check", "release", "record"));

    /** GitHub adds {@code success()} to a condition without such a function, and then skips the job. */
    private static final Map<String, String> CONDITIONS = Map.of(
            "check",
            "",
            "build",
            "${{ needs.check.outputs.plan == 'new' }}",
            "verify",
            "",
            "release",
            "${{ !cancelled() && needs.check.result == 'success' && (needs.check.outputs.plan != 'new' ||"
                    + " needs.verify.result == 'success') }}",
            "record",
            "${{ !cancelled() && needs.release.result == 'success' && inputs.target != 'rehearsal' }}",
            "packages",
            "${{ !cancelled() && needs.record.result == 'success' && endsWith(inputs.target, 'github-packages') }}");

    /** The steps of {@code release} that do not always run. No other step in any job has a condition. */
    private static final Map<String, String> CONDITIONS_OF_STEPS = Map.ofEntries(
            entry("Stop if another run has used the number in the meantime", IS_NEW),
            entry("Take the finished files", IS_NEW),
            entry("Stop if a finished file is missing or has changed", IS_NEW),
            entry("Set up Java", IS_NEW),
            entry("Install Maven", IS_NEW),
            entry("Sign the files", IS_NEW),
            entry("Check the signatures", IS_NEW),
            entry("Pack the files for Maven Central without an upload, and check the package", IS_NEW),
            entry("Take the files from Maven Central", "${{ env.PLAN != 'new' }}"),
            entry(
                    "Stop if the tag has moved since Maven Central got the version",
                    "${{ env.PLAN == 'complete-and-record' }}"),
            entry("Maven Central, find out about earlier attempts", IS_NEW),
            entry(UPLOAD, "${{ env.PLAN == 'new' && env.TARGET != 'github-packages' }}"),
            entry("Maven Central, publish", "${{ steps.upload.outcome == 'success' && env.TARGET != 'rehearsal' }}"),
            entry(
                    "Maven Central, wait until the version is published",
                    "${{ steps.upload.outcome == 'success' && env.TARGET != 'rehearsal' }}"),
            entry(
                    "Maven Central, remove an upload that was not published",
                    "${{ always() && steps.upload.outcome != 'skipped' && steps.upload.outcome != '' }}"));

    /** The only steps of {@code release} that get a secret. */
    private static final Map<String, Set<String>> SECRETS = Map.of(
            "Sign the files",
            KEY,
            "Stop if the tag has moved since Maven Central got the version",
            TOKEN,
            "Maven Central, find out about earlier attempts",
            TOKEN,
            UPLOAD,
            TOKEN,
            "Maven Central, publish",
            TOKEN,
            "Maven Central, wait until the version is published",
            TOKEN,
            "Maven Central, remove an upload that was not published",
            TOKEN);

    /** The question whether a secret is visible outside of the environment. Its answer is no secret. */
    private static final String EXPOSED = "${{ secrets.GPG_PRIVATE_KEY != '' || secrets.GPG_PASSPHRASE != '' ||"
            + " secrets.CENTRAL_SONATYPE_TOKEN_USERNAME != '' || secrets.CENTRAL_SONATYPE_TOKEN_PASSWORD != '' }}";

    private static final Pattern SECRET = Pattern.compile("\\$\\{\\{ secrets\\.(\\w+) }}");

    private static final String SETTINGS = "mvn --settings \"$GITHUB_WORKSPACE/.github/release/settings.xml\""
            + " org.codehaus.mojo:build-helper-maven-plugin:attach-artifact@attach-finished";
    private static final String PUBLISH = SETTINGS
            + " org.codehaus.mojo:build-helper-maven-plugin:attach-artifact@attach-signatures"
            + " org.sonatype.central:central-publishing-maven-plugin:publish"
            + " -DcentralBaseUrl=https://central.sonatype.com -DpublishingServerId=central-portal"
            + " -DautoPublish=false -DwaitForPublishCompletion=false -DwaitUntil=validated";

    /** Every call of Maven in the whole file, word for word. */
    private static final Map<String, List<String>> CALLS = Map.of(
            "check", List.of(),
            "build", List.of("mvn --show-version verify"),
            "verify", List.of(),
            "release",
                    List.of(
                            SETTINGS + " org.apache.maven.plugins:maven-gpg-plugin:sign -Dgpg.signer=bc"
                                    + " -Dgpg.bestPractices=true",
                            PUBLISH + " -DskipUpload=true",
                            PUBLISH + " \"-DdeploymentName=$DEPLOYMENT_NAME\""),
            "record", List.of(),
            "packages", List.of());

    private static String text;
    private static String script;

    @BeforeAll
    static void readTheFiles() throws IOException {
        text = Files.readString(FILE);
        script = Files.readString(SCRIPT);
    }

    @Test
    void theReleaseFollowsTheRules() {
        assertEquals(List.of(), problems(text));
    }

    private static List<String> problems(String text) {
        Map<String, Object> workflow = Yaml.parse(text);
        Map<String, Object> jobs = map(workflow, "jobs");
        List<String> problems = new ArrayList<>();
        checkTheStart(problems, workflow);
        if (!jobs.keySet().equals(RIGHTS.keySet())) {
            problems.add("the jobs are not the six of the contract");
            return problems;
        }
        jobs.forEach((id, job) -> {
            checkJob(problems, id, job);
            checkSecrets(problems, id, job);
            checkCaches(problems, id, job);
            checkArtifacts(problems, id, job);
            require(problems, callsOfMaven(job).equals(CALLS.get(id)), id + ": Maven is called in another way");
        });
        require(
                problems,
                texts(workflow.get("env")).noneMatch(ReleaseWorkflowRulesTest::namesASecret),
                "the whole workflow gets a secret");
        require(
                problems,
                script.contains("\nUPLOAD_STEP='" + UPLOAD + "'\n")
                        && names(jobs.get("release")).contains(UPLOAD),
                "central.sh looks for another name of the step that uploads");
        return problems;
    }

    private static void checkTheStart(List<String> problems, Map<String, Object> workflow) {
        Map<String, Object> triggers = map(workflow, "on");
        Map<String, Object> inputs = map(map(triggers, "workflow_dispatch"), "inputs");
        require(problems, triggers.keySet().equals(Set.of("workflow_dispatch")), "it has another trigger");
        require(
                problems,
                inputs.keySet().equals(Set.of("tag", "target"))
                        && inputs.values().stream()
                                .allMatch(input -> value(input, "required").equals("true"))
                        && list(inputs.get("target"), "options")
                                .equals(List.of(
                                        "maven-central",
                                        "maven-central-and-github-packages",
                                        "github-packages",
                                        "rehearsal")),
                "it has other inputs");
        require(
                problems,
                value(workflow, "run-name").equals("Release ${{ inputs.tag }} (${{ inputs.target }})"),
                "the name of a run does not contain the tag in the form that central.sh looks for");
        require(
                problems,
                map(workflow, "concurrency")
                        .equals(Map.of("group", "release", "cancel-in-progress", "false", "queue", "max")),
                "two releases can run at the same time, or one can be cut off");
    }

    private static void checkJob(List<String> problems, String id, Object job) {
        require(problems, map(job, "permissions").equals(RIGHTS.get(id)), id + ": it has other rights");
        require(problems, value(job, "needs").equals(NEEDS.get(id)), id + ": it waits for other jobs");
        require(problems, value(job, "if").equals(CONDITIONS.get(id)), id + ": it has another condition");
        require(
                problems,
                value(job, "environment").equals(id.equals("release") ? "release" : ""),
                id + ": it has another environment");
        require(
                problems,
                ((Map<?, ?>) job)
                        .keySet().stream()
                                .allMatch(Set.of(
                                        "name",
                                        "needs",
                                        "if",
                                        "runs-on",
                                        "timeout-minutes",
                                        "environment",
                                        "permissions",
                                        "outputs",
                                        "env",
                                        "steps")::contains),
                id + ": it has an entry that is not known here");
        Map<String, String> conditions = new LinkedHashMap<>();
        for (Object step : list(job, "steps")) {
            if (!value(step, "if").equals("")) {
                conditions.put(value(step, "name").toString(), value(step, "if").toString());
            }
            require(
                    problems,
                    value(step, "continue-on-error").equals(""),
                    id + ": " + value(step, "name") + ": a failure does not stop the job");
        }
        require(
                problems,
                conditions.equals(id.equals("release") ? CONDITIONS_OF_STEPS : Map.of()),
                id + ": a step has another condition");
    }

    /** FC-19: only the steps of {@code release} that need a secret get it, and none gets the key and the token. */
    private static void checkSecrets(List<String> problems, String id, Object job) {
        Map<String, Set<String>> found = new LinkedHashMap<>();
        for (Object step : list(job, "steps")) {
            String name = value(step, "name").toString();
            List<String> values = map(step, "env").values().stream()
                    .map(Object::toString)
                    .filter(ReleaseWorkflowRulesTest::namesASecret)
                    .toList();
            boolean onlyInEnv =
                    texts(step).filter(ReleaseWorkflowRulesTest::namesASecret).count() == values.size();
            if (id.equals("check") && values.equals(List.of(EXPOSED)) && onlyInEnv) {
                continue;
            }
            if (!onlyInEnv
                    || !values.stream().allMatch(value -> SECRET.matcher(value).matches())) {
                problems.add(id + ": " + name + ": it uses a secret in another way than as a variable of its own");
            } else if (!values.isEmpty()) {
                found.put(
                        name,
                        Set.copyOf(values.stream()
                                .map(value -> SECRET.matcher(value).replaceFirst("$1"))
                                .toList()));
            }
        }
        require(
                problems,
                found.equals(id.equals("release") ? SECRETS : Map.of()),
                id + ": another step gets a secret, or one gets another secret");
        Map<String, Object> rest = new LinkedHashMap<>(asMap(job));
        rest.remove("steps");
        require(
                problems,
                texts(rest).noneMatch(ReleaseWorkflowRulesTest::namesASecret),
                id + ": the whole job gets a secret");
        if (id.equals("check")) {
            require(
                    problems,
                    texts(job).anyMatch(EXPOSED::equals),
                    "check: it does not ask whether each secret is hidden");
        }
    }

    /** Outside of an expression, the word is only a part of a message or of a name. */
    private static boolean namesASecret(String text) {
        return text.matches("(?is).*\\$\\{\\{.*\\bsecrets\\b.*");
    }

    /** FC-22 and FC-23: also in a repeated run, because this is another attempt of the same jobs. */
    private static void checkCaches(List<String> problems, String id, Object job) {
        require(problems, value(job, "cache-mode").equals(""), id + ": it can use a cache");
        for (Object step : list(job, "steps")) {
            String action = value(step, "uses").toString().replaceFirst("@.*", "");
            Set<String> known = Set.of(
                    "",
                    "actions/checkout",
                    "actions/setup-java",
                    "actions/upload-artifact",
                    "actions/download-artifact");
            require(problems, known.contains(action), id + ": the action " + action + " is not known here");
            if (action.equals("actions/setup-java")) {
                require(
                        problems,
                        map(step, "with").equals(Map.of("distribution", "temurin", "java-version", "21")),
                        id + ": " + value(step, "name") + ": it uses another Java or a cache");
            }
            if (action.equals("actions/checkout")) {
                require(
                        problems,
                        Set.of("fetch-depth", "persist-credentials")
                                .containsAll(map(step, "with").keySet()),
                        id + ": " + value(step, "name") + ": it takes something else than the commit of the run");
            }
        }
    }

    /** FC-23: a later job takes an artifact by the number that the job that has stored it hands over. */
    private static void checkArtifacts(List<String> problems, String id, Object job) {
        for (Object step : list(job, "steps")) {
            String action = value(step, "uses").toString();
            Map<String, Object> options = map(step, "with");
            String name = id + ": " + value(step, "name") + ": ";
            if (action.startsWith("actions/download-artifact@")) {
                String from = Set.of("verify", "release").contains(id) ? "build" : "release";
                require(
                        problems,
                        options.keySet().equals(Set.of("artifact-ids", "path"))
                                && options.get("artifact-ids").equals("${{ needs." + from + ".outputs.files }}"),
                        name + "it does not take the artifact by its number");
            }
            if (action.startsWith("actions/upload-artifact@")) {
                require(
                        problems,
                        options.getOrDefault("name", "").toString().endsWith("-${{ github.run_attempt }}")
                                && !options.containsKey("overwrite")
                                && "error".equals(options.get("if-no-files-found")),
                        name + "another attempt could replace the artifact, or it can be empty");
                require(
                        problems,
                        value(step, "id").equals("keep")
                                && value(map(job, "outputs"), "files").equals("${{ steps.keep.outputs.artifact-id }}"),
                        name + "the job does not hand over the number of the artifact");
            }
        }
    }

    /** Every command with Maven, with its lines put together. */
    private static List<String> callsOfMaven(Object job) {
        return list(job, "steps").stream()
                .flatMap(step -> value(step, "run")
                        .toString()
                        .replaceAll(" *\\\\\\n *", " ")
                        .lines())
                .map(String::strip)
                .filter(line -> line.matches("(.*[\\s;|&(\"/])?(mvn|mvnw|java)([\\s\"].*)?"))
                .toList();
    }

    private static List<String> names(Object job) {
        return list(job, "steps").stream()
                .map(step -> value(step, "name").toString())
                .toList();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object job) {
        return (Map<String, Object>) job;
    }

    private static void require(List<String> problems, boolean condition, String problem) {
        if (!condition) {
            problems.add(problem);
        }
    }

    /** ci-and-release.md, "Jobs": one fixed pair, which is also one of the checks. */
    @Test
    void theReleaseUsesAPairThatTheChecksUseToo() throws IOException {
        Map<String, Object> jobs = map(Yaml.parse(Files.readString(Path.of(".github/workflows/ci.yml"))), "jobs");
        Object release = Yaml.parse(text).get("env");
        List<?> pairs = list(map(map(jobs.get("verify"), "strategy"), "matrix"), "version");

        assertTrue(pairs.contains(Map.of(
                "java", "21",
                "maven", value(release, "MAVEN_VERSION"),
                "maven-sha512", value(release, "MAVEN_SHA512"))));
        for (String job : List.of("workflows", "release")) {
            Object install = list(jobs.get(job), "steps").stream()
                    .filter(step -> value(step, "name").equals("Install Maven"))
                    .findFirst()
                    .orElseThrow();
            assertEquals(
                    Map.of(
                            "MAVEN_VERSION", value(release, "MAVEN_VERSION"),
                            "MAVEN_SHA512", value(release, "MAVEN_SHA512")),
                    value(install, "env"));
        }
    }

    /** Without these two commands, nobody would notice a mistake in the release before the first one. */
    @Test
    void theChecksTestTheReleaseToo() throws IOException {
        Map<String, Object> jobs = map(Yaml.parse(Files.readString(Path.of(".github/workflows/ci.yml"))), "jobs");
        List<Object> commands = Stream.of("workflows", "release")
                .flatMap(job -> list(jobs.get(job), "steps").stream())
                .map(step -> value(step, "run"))
                .toList();

        assertTrue(commands.contains("python3 -I .github/release/check-pom.py pom.xml"));
        assertTrue(commands.contains("bash .github/release/tests/run.sh $CASES"));
    }

    /** SEC-051: the job with the unit tests cannot notice that it leaves them out. So another job runs these rules. */
    @Test
    void aJobWithoutTheUnitTestsChecksTheRules() throws IOException {
        Map<String, Object> jobs = map(Yaml.parse(Files.readString(Path.of(".github/workflows/ci.yml"))), "jobs");

        assertTrue(list(jobs.get("workflows"), "steps").stream()
                .map(step -> value(step, "run").toString().strip())
                .anyMatch("""
                        mvn --batch-mode --show-version test \\
                          -Dtest=WorkflowRulesTest,ReleaseWorkflowRulesTest,WebsiteWorkflowRulesTest,PartsOfTheChecksTest"""::equals));
    }

    // ---- Wrong versions of the file ----

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            '  workflow_dispatch:'  | '  push:\n    tags: ["v*"]\n  workflow_dispatch:' | it has another trigger
            '  workflow_dispatch:'  | '  schedule: weekly\n  workflow_dispatch:'        | it has another trigger
            '          - rehearsal' | '          - rehearsal\n          - everything'   | it has other inputs
            'run-name: Release ${{ inputs.tag }}' | 'run-name: Release of ${{ inputs.tag }}' | the name of a run does not contain the tag in the form that central.sh looks for
            '  queue: max'          | '  queue: "1"'                                    | two releases can run at the same time, or one can be cut off
            '  cancel-in-progress: false' | '  cancel-in-progress: true'                | two releases can run at the same time, or one can be cut off
            '  build:\n'            | '  other:\n'                                      | the jobs are not the six of the contract
            '      contents: write # create' | '      contents: read # create'          | record: it has other rights
            '      actions: read # who' | '      contents-2: write # a\n      actions: read # who' | release: it has other rights
            '    environment: release\n' | ''                                           | release: it has another environment
            '    environment: release\n' | '    environment: other\n'                   | release: it has another environment
            '    needs: check\n'     | '    needs: check\n    environment: release\n'   | build: it has another environment
            '    needs: check\n'     | '    needs: check\n    container: example\n'     | build: it has an entry that is not known here
            '    needs: check\n'     | ''                                               | build: it waits for other jobs
            """)
    void refusesAnotherStartOrOtherJobs(String right, String wrong, String problem) {
        assertEquals(List.of(problem), problems(harm(right, wrong)));
    }

    /** Among them the condition with which a skipped or cancelled {@code verify} would be enough. */
    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            needs.verify.result == 'success')  | needs.verify.result != 'failure')      | release: it has another condition
            needs.verify.result == 'success')  | needs.verify.result == 'skipped')      | release: it has another condition
            '!cancelled() && needs.check.result' | 'always() && needs.check.result'     | release: it has another condition
            needs.check.result == 'success' && | needs.check.result != 'cancelled' &&   | release: it has another condition
            needs.record.result == 'success'   | needs.record.result != 'failure'       | packages: it has another condition
            needs.release.result == 'success'  | needs.release.result != 'failure'      | record: it has another condition
            && inputs.target != 'rehearsal' }} | }}                                     | record: it has another condition
            endsWith(inputs.target, 'github-packages') | true                           | packages: it has another condition
            env.TARGET != 'github-packages' }} | true }}                                | release: a step has another condition
            && env.TARGET != 'rehearsal' }}    | }}                                     | release: a step has another condition
            always() && steps.upload.outcome   | steps.upload.outcome                   | release: a step has another condition
            '        if: ${{ env.PLAN != ''new'' }}\n' | ''                             | release: a step has another condition
            '      - name: Check the tag\n'    | '      - name: Check the tag\n        if: ${{ always() }}\n' | check: a step has another condition
            '      - name: Check the tag\n'    | '      - name: Check the tag\n        continue-on-error: true\n' | check: Check the tag: a failure does not stop the job
            """)
    void refusesAnotherCondition(String right, String wrong, String problem) {
        assertEquals(List.of(problem), problems(harm(right.replace("''", "'"), wrong)));
    }

    /** FC-19 and scenario 3 of Story 8. */
    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            '  NAMESPACE: org.eclipse.csi' | '  KEY: ${{ secrets.GPG_PRIVATE_KEY }}\n  NAMESPACE: org.eclipse.csi' | the whole workflow gets a secret
            '      PLAN: ${{ needs' | '      KEY: ${{ secrets.GPG_PRIVATE_KEY }}\n      PLAN: ${{ needs' | release: the whole job gets a secret
            '      COMMIT: ${{ needs.check.outputs.commit }}' | '      KEY: ${{ secrets.GPG_PRIVATE_KEY }}\n      COMMIT: ${{ needs.check.outputs.commit }}' | build: the whole job gets a secret
            '      COMMIT: ${{ needs.check.outputs.commit }}' | '      ALL: ${{ toJSON(secrets) }}\n      COMMIT: ${{ needs.check.outputs.commit }}' | build: the whole job gets a secret
            '          MAVEN_GPG_KEY: ${{' | '          TOKEN: ${{ secrets.CENTRAL_SONATYPE_TOKEN_PASSWORD }}\n          MAVEN_GPG_KEY: ${{' | release: another step gets a secret, or one gets another secret
            '          NUMBER: ${{' | '          KEY: ${{ secrets.GPG_PRIVATE_KEY }}\n          NUMBER: ${{' | release: another step gets a secret, or one gets another secret
            '      - name: Install Maven\n' | '      - name: Install Maven\n        env:\n          KEY: ${{ secrets.GPG_PRIVATE_KEY }}\n' | build: another step gets a secret, or one gets another secret
            '      - name: Check all files\n        env:\n' | '      - name: Check all files\n        env:\n          KEY: ${{ secrets.GPG_PRIVATE_KEY }}\n' | release: another step gets a secret, or one gets another secret
            '      - name: Install Maven\n' | '      - name: Install Maven\n        env:\n          KEY: ${{ secrets[''GPG_PRIVATE_KEY''] }}\n' | build: Install Maven: it uses a secret in another way than as a variable of its own;build: another step
            """)
    void refusesAnotherUseOfASecret(String right, String wrong, String problem) {
        assertTrue(
                problems(harm(right, wrong.replace("''", "'"))).contains(problem.replaceFirst(";.*", "")),
                () -> problems(harm(right, wrong.replace("''", "'"))).toString());
    }

    /** Every step could then read the key, also Maven while it talks to Maven Central. */
    @Test
    void refusesTheFourSecretsForTheWholeJob() {
        StringBuilder secrets = new StringBuilder();
        Stream.concat(KEY.stream(), TOKEN.stream())
                .sorted()
                .forEach(name -> secrets.append("      ")
                        .append(name)
                        .append(": ${{ secrets.")
                        .append(name)
                        .append(" }}\n"));

        assertEquals(
                List.of("release: the whole job gets a secret"),
                problems(harm("      PLAN: ${{ needs", secrets + "      PLAN: ${{ needs")));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                " || secrets.GPG_PASSPHRASE != ''",
                "secrets.GPG_PRIVATE_KEY != '' || ",
                " || secrets.CENTRAL_SONATYPE_TOKEN_PASSWORD != ''"
            })
    void refusesACheckThatForgetsASecret(String part) {
        assertTrue(problems(harm(part, "")).contains("check: it does not ask whether each secret is hidden"));
    }

    /** FC-22 and FC-23. */
    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            '          java-version: 21\n' | '          java-version: 21\n          cache: maven\n' | build: Set up Java: it uses another Java or a cache
            '    needs: check\n' | '    needs: check\n    cache-mode: read\n' | build: it has an entry that is not known here;build: it can use a cache
            '      - name: Install Maven\n' | '      - name: Keep\n        uses: actions/cache@aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa # v6\n      - name: Install Maven\n' | build: the action actions/cache is not known here
            '          artifact-ids: ${{ needs.build.outputs.files }}' | '          name: built-1' | verify: Take the finished files: it does not take the artifact by its number
            '          artifact-ids: ${{ needs.build.outputs.files }}' | '          pattern: built-*' | verify: Take the finished files: it does not take the artifact by its number
            '          artifact-ids: ${{ needs.release.outputs.files }}' | '          artifact-ids: ${{ needs.release.outputs.files }}\n          run-id: 1' | record: Take all files: it does not take the artifact by its number
            '          artifact-ids: ${{ needs.release.outputs.files }}' | '          artifact-ids: ${{ needs.check.outputs.files }}' | record: Take all files: it does not take the artifact by its number
            '          name: built-${{ github.run_attempt }}' | '          name: built' | build: Hand over the finished files: another attempt could replace the artifact, or it can be empty
            '          name: files-${{ github.run_attempt }}' | '          overwrite: true\n          name: files-${{ github.run_attempt }}' | release: Hand over all files: another attempt could replace the artifact, or it can be empty
            '      files: ${{ steps.keep.outputs.artifact-id }}' | '      files: built' | build: Hand over the finished files: the job does not hand over the number of the artifact
            '          fetch-depth: 0\n' | '          fetch-depth: 0\n          ref: ${{ inputs.tag }}\n' | check: Check out the main branch: it takes something else than the commit of the run
            """)
    void refusesACacheAndAnotherWayToTakeAFile(String right, String wrong, String problems) {
        assertEquals(List.of(problems.split(";")), problems(harm(right, wrong)));
    }

    /** In {@code release}, no phase, no other goal, and no option that the contract does not name. */
    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            '            org.apache.maven.plugins:maven-gpg-plugin:sign \\\n' | '            verify org.apache.maven.plugins:maven-gpg-plugin:sign \\\n' | release
            '            -Dgpg.signer=bc \\\n' | ''                                    | release
            '-Dgpg.bestPractices=true'     | '-Dgpg.bestPractices=true -X'             | release
            '-DautoPublish=false'          | '-DautoPublish=true'                      | release
            '            -DwaitForPublishCompletion=false \\\n' | ''                   | release
            '-DwaitUntil=validated'        | '-DwaitUntil=published'                   | release
            '            -DskipUpload=true\n' | '            -DskipUpload=false\n'     | release
            'https://central.sonatype.com \\' | 'https://example.org \\'               | release
            'publishingServerId=central-portal' | 'publishingServerId=central'         | release
            '"-DdeploymentName=$DEPLOYMENT_NAME"' | '"-DdeploymentName=release"'       | release
            '        run: bash .github/release/install-maven.sh\n' | '        run: |\n          bash .github/release/install-maven.sh\n          mvn --version\n' | build
            '          mvn --show-version verify' | '          mvn --show-version deploy' | build
            """)
    void refusesAnotherCallOfMaven(String right, String wrong, String job) {
        assertEquals(List.of(job + ": Maven is called in another way"), problems(harm(right, wrong)));
    }

    @Test
    void refusesAnotherNameOfTheStepThatUploads() {
        assertTrue(problems(harm("- name: " + UPLOAD, "- name: Maven Central, upload"))
                .contains("central.sh looks for another name of the step that uploads"));
    }

    private static String harm(String right, String wrong) {
        return WorkflowRulesTest.harm(text, right, wrong);
    }
}
