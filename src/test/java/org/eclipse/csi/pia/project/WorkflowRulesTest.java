package org.eclipse.csi.pia.project;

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
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The rules of the project for its workflows and for the weekly updates: ci-and-release.md, "Rules for every workflow",
 * "The checks", "The list of dependencies" and "Updates". They add to {@code zizmor} what it does not ask.
 */
class WorkflowRulesTest {
    private static final Path FOLDER = Path.of(".github");

    /** An action with its full commit SHA and, in a comment, the version that belongs to it. */
    private static final Pattern PINNED = Pattern.compile("[\\w.-]+/[\\w./-]+@[0-9a-f]{40} # v\\d+(\\.\\d+)*");

    /** Every way to take the output of a script in Bash, and the only one that stops if the script has failed. */
    private static final Pattern OUTPUT = Pattern.compile("`|\\$\\((?!\\()|[<>]\\(");

    private static final Pattern ASSIGNMENT = Pattern.compile("\\w+=(\"?)\\$\\(((?!`|\\$\\(|[<>]\\().)+\\)\\1");

    /** The job in {@code ci.yml} that stores the SNAPSHOT version. */
    private static final String SNAPSHOT = "snapshot";

    /** The job in {@code ci.yml} that checks the website, and all commands that it runs. */
    private static final String WEBSITE = "website";

    private static final List<String> WEBSITE_COMMANDS =
            List.of("python3 -m unittest discover --start-directory website/tests", """
            python3 website/website.py build
            python3 website/website.py check target/website/files""", """
            python3 website/website.py build --rehearse-release
            python3 website/website.py check target/website/files""");

    /** The only other workflow with a job that can write, and this job. */
    private static final String WEBSITE_FILE = "website.yml";

    private static final String PUBLISH = "publish";

    /** Triggers that give a workflow more rights than the code of a pull request may have. */
    private static final Set<String> FORBIDDEN_TRIGGERS =
            Set.of("pull_request_target", "workflow_run", "issue_comment");

    @Test
    void everyWorkflowFollowsTheRules() throws IOException {
        List<String> problems = new ArrayList<>();
        List<Path> files;
        try (Stream<Path> all = Files.list(FOLDER.resolve("workflows"))) {
            files = all.sorted().toList();
        }
        for (Path file : files) {
            problems.addAll(problems(file.getFileName().toString(), Files.readString(file)));
        }

        assertTrue(files.contains(FOLDER.resolve("workflows/ci.yml")));
        assertEquals(List.of(), problems);
    }

    @Test
    void theWeeklyUpdatesFollowTheRules() throws IOException {
        assertEquals(List.of(), problemsOfTheUpdates(Files.readString(FOLDER.resolve("dependabot.yml"))));
    }

    /** What is wrong with a workflow, with the name of its file at the beginning. */
    private static List<String> problems(String file, String text) {
        List<String> problems = new ArrayList<>();
        try {
            Map<String, Object> workflow = Yaml.parse(text);
            checkEveryWorkflow(problems, workflow, text);
            checkTheTriggers(problems, workflow, file.equals(WEBSITE_FILE));
            if (file.equals("ci.yml")) {
                checkTheChecks(problems, workflow);
                checkTheWebsite(problems, map(workflow, "jobs"));
                checkTheSnapshot(problems, map(map(workflow, "jobs"), SNAPSHOT));
            }
            if (file.equals("dependency-graph.yml")) {
                checkTheListOfDependencies(problems, text);
            } else if (!file.equals("release.yml")) {
                checkThatNothingIsAtRisk(
                        problems,
                        workflow,
                        Map.of("ci.yml", SNAPSHOT, WEBSITE_FILE, PUBLISH).getOrDefault(file, ""));
            }
        } catch (IllegalArgumentException e) {
            problems.add(e.getMessage());
        }
        return problems.stream().map(problem -> file + ": " + problem).toList();
    }

    private static void checkEveryWorkflow(List<String> problems, Map<String, Object> workflow, String text) {
        require(problems, Map.of().equals(workflow.get("permissions")), "the workflow has rights");
        require(problems, "none".equals(workflow.get("cache-mode")), "cache-mode is not none");
        require(
                problems,
                texts(workflow).noneMatch(value -> value.equals("run-id") || value.contains("gh run download")),
                "it takes an artifact of another run");
        checkCommentsOfRightsAndActions(problems, text);

        map(workflow, "jobs").forEach((id, job) -> {
            String name = "job " + id + ": ";
            require(problems, value(job, "permissions") instanceof Map, name + "it does not name its rights");
            require(problems, value(job, "timeout-minutes").toString().matches("\\d+"), name + "it has no time limit");
            for (Object step : list(job, "steps")) {
                checkStep(problems, name, step, "bash".equals(value(map(map(workflow, "defaults"), "run"), "shell")));
            }
        });
    }

    private static void checkStep(List<String> problems, String job, Object step, boolean usesBash) {
        String name = job + value(step, "name") + ": ";
        if (value(step, "uses").toString().startsWith("actions/checkout@")) {
            require(
                    problems,
                    "false".equals(value(map(step, "with"), "persist-credentials")),
                    name + "persist-credentials is not false");
        }
        String commands = value(step, "run").toString();
        if (!commands.isEmpty()) {
            require(problems, usesBash && value(step, "shell").equals(""), name + "the shell is not the default bash");
            require(problems, !commands.contains("${{"), name + "a command contains an expression");
            require(
                    problems,
                    commands.lines()
                            .map(String::strip)
                            .allMatch(line -> !OUTPUT.matcher(line).find()
                                    || ASSIGNMENT.matcher(line).matches()),
                    name + "the output of a script is not taken with an assignment on a line of its own");
        }
    }

    /** The reader of the workflows passes over comments. Each right and each action stands on a line of its own. */
    private static void checkCommentsOfRightsAndActions(List<String> problems, String text) {
        List<String> lines = text.lines().toList();
        int rights = Integer.MAX_VALUE;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            int indentation = line.length() - line.stripLeading().length();
            if (indentation <= rights) {
                rights = line.strip().equals("permissions:") ? indentation : Integer.MAX_VALUE;
            } else {
                require(problems, line.matches(".* # \\S.*"), "line " + (i + 1) + ": no comment explains this right");
            }
            String action = line.strip().replaceFirst("^(- )?uses: *", "");
            require(
                    problems,
                    action.equals(line.strip()) || PINNED.matcher(action).matches(),
                    "line " + (i + 1)
                            + ": the action is not pinned to a full commit SHA with its version in a comment");
        }
    }

    /**
     * 004, FR-033: only the website may start after another workflow, and only after a release on the main branch.
     * {@link WebsiteWorkflowRulesTest} compares the condition that says which run counts.
     */
    private static void checkTheTriggers(List<String> problems, Map<String, Object> workflow, boolean isWebsite) {
        boolean afterARelease = map(workflow, "on")
                .getOrDefault("workflow_run", "")
                .equals(Map.of(
                        "workflows", List.of("Release"), "types", List.of("completed"), "branches", List.of("main")));
        texts(workflow.get("on"))
                .filter(FORBIDDEN_TRIGGERS::contains)
                .filter(trigger -> !(isWebsite && afterARelease && trigger.equals("workflow_run")))
                .forEach(trigger -> problems.add("the trigger " + trigger + " is forbidden"));
    }

    /**
     * SEC-009a: outside of {@code release.yml}, no workflow has anything that the code of a stranger could abuse. Other
     * rules compare the steps of the job that is an exception.
     */
    private static void checkThatNothingIsAtRisk(
            List<String> problems, Map<String, Object> workflow, String exception) {
        map(workflow, "jobs")
                .forEach((id, job) -> require(
                        problems,
                        id.equals(exception)
                                || map(job, "permissions").entrySet().stream()
                                        .allMatch(right -> right.getValue().equals("read")
                                                && !right.getKey().equals("id-token")),
                        "job " + id + ": it has a right to write or id-token"));
        require(
                problems,
                texts(workflow).noneMatch(value -> value.matches("(?is).*\\bsecrets\\b.*")),
                "it uses a secret");
    }

    /** 002, FR-006: the only check that the rule for {@code main} requires. GitHub counts a skipped check as passed. */
    private static void checkTheChecks(List<String> problems, Map<String, Object> workflow) {
        Map<String, Object> jobs = map(workflow, "jobs");
        List<String> last = jobs.keySet().stream()
                .filter(id -> value(jobs.get(id), "name").equals("All checks passed"))
                .toList();
        if (last.size() != 1) {
            problems.add("there is not exactly one job All checks passed");
            return;
        }
        // The job with the SNAPSHOT version is no check. It comes after them.
        List<String> others = jobs.keySet().stream()
                .filter(id -> !last.contains(id) && !id.equals(SNAPSHOT))
                .toList();
        Object job = jobs.get(last.get(0));
        String name = "job " + last.get(0) + ": ";
        require(problems, value(job, "if").equals("${{ always() }}"), name + "it does not always run");
        require(problems, value(job, "needs").equals(others), name + "it does not need every other job");
        List<?> steps = list(job, "steps");
        String success = String.join(" ", Collections.nCopies(others.size(), "success"));
        require(
                problems,
                steps.size() == 1
                        && map(steps.get(0), "env").equals(Map.of("RESULTS", "${{ join(needs.*.result, ' ') }}"))
                        && value(steps.get(0), "run").equals("test \"$RESULTS\" = \"" + success + "\""),
                name + "it accepts another result than " + success);
        // The result of such a job is a success, even if it has failed.
        require(
                problems,
                texts(workflow).noneMatch("continue-on-error"::equals),
                "a check that fails counts as passed");
        require(
                problems,
                map(workflow, "on").equals(Map.of("pull_request", "", "push", Map.of("branches", List.of("main")))),
                "it does not check every pull request and every change on main");
    }

    /**
     * 004, FR-026 and FR-027: both versions of the website are built and checked as they would be published. The job
     * can read the source and nothing else.
     */
    private static void checkTheWebsite(List<String> problems, Map<String, Object> jobs) {
        if (!jobs.containsKey(WEBSITE)) {
            problems.add("there is no job " + WEBSITE);
            return;
        }
        Object job = jobs.get(WEBSITE);
        String name = "job " + WEBSITE + ": ";
        require(problems, map(job, "permissions").equals(Map.of("contents", "read")), name + "it has other rights");
        require(problems, value(job, "if").equals(""), name + "it does not always run");
        List<?> steps = list(job, "steps");
        require(
                problems,
                steps.stream()
                        .map(step -> value(step, "run").toString().strip())
                        .filter(run -> !run.isEmpty())
                        .toList()
                        .equals(WEBSITE_COMMANDS),
                name + "it runs other commands");
        require(
                problems,
                steps.stream()
                        .map(step -> value(step, "uses").toString().replaceFirst("@.*", ""))
                        .filter(action -> !action.isEmpty())
                        .toList()
                        .equals(List.of("actions/checkout", "actions/upload-artifact")),
                name + "it uses other actions");
        require(
                problems,
                texts(job).noneMatch(text -> text.contains("github.token"))
                        && !texts(job).anyMatch("env"::equals),
                name + "a step has a token or a variable");
    }

    /**
     * 002, FR-010 and FR-021: the only job of the checks with a right to write. It runs neither for a pull request nor
     * after a check that has failed, and it does not run the code of the project: it has no checkout, and Maven only
     * stores finished files. Only the step that stores them has the token.
     */
    private static void checkTheSnapshot(List<String> problems, Map<String, Object> job) {
        String name = "job " + SNAPSHOT + ": ";
        List<?> steps = list(job, "steps");
        Object last = steps.isEmpty() ? Map.of() : steps.get(steps.size() - 1);
        require(
                problems,
                job.keySet()
                        .equals(Set.of("name", "needs", "if", "runs-on", "timeout-minutes", "permissions", "steps")),
                name + "an entry is missing or not known here");
        require(problems, value(job, "needs").equals("required"), name + "it does not wait for all checks");
        // Without a function such as always(), GitHub starts the job only if all jobs before it have succeeded.
        require(
                problems,
                value(job, "if").equals("${{ github.event_name == 'push' && github.ref == 'refs/heads/main' }}"),
                name + "it runs for something else than a change on main");
        require(problems, map(job, "permissions").equals(Map.of("packages", "write")), name + "it has other rights");
        require(
                problems,
                steps.stream()
                        .map(step -> value(step, "uses").toString().replaceFirst("@.*", ""))
                        .toList()
                        .equals(List.of("actions/setup-java", "", "actions/download-artifact", "")),
                name + "it has other steps");
        require(
                problems,
                steps.stream()
                                .filter(step -> step != last)
                                .noneMatch(step -> texts(step)
                                        .anyMatch(
                                                text -> text.contains("github.token") || text.contains("GITHUB_TOKEN")))
                        && map(last, "env").equals(Map.of("GITHUB_TOKEN", "${{ github.token }}")),
                name + "another step has the token");
        require(
                problems,
                value(last, "run")
                                .toString()
                                .lines()
                                .map(String::strip)
                                .filter(line -> line.matches("(.*\\W)?mvn\\b.*"))
                                .toList()
                                .equals(List.of("mvn --batch-mode --settings \"$RUNNER_TEMP/settings.xml\" \\"))
                        && value(last, "run")
                                .toString()
                                .lines()
                                .map(String::strip)
                                .anyMatch(line -> line.matches(
                                        "org\\.apache\\.maven\\.plugins:maven-deploy-plugin:[\\d.]+:deploy-file"
                                                + " \\\\")),
                name + "Maven does something else than to store files");
    }

    /**
     * SEC-009a: next to the right to write, no other code can run. Everything has to be as in the workflow below. Only
     * the versions of the two actions can be different.
     */
    private static void checkTheListOfDependencies(List<String> problems, String text) {
        String versions = "@[0-9a-f]{40}\\b";
        require(
                problems,
                Yaml.parse(text.replaceAll(versions, "")).equals(Yaml.parse(DEPENDENCY_GRAPH.replaceAll(versions, ""))),
                "it differs from the only workflow outside of release.yml that may have contents: write");
    }

    private static List<String> problemsOfTheUpdates(String text) {
        List<String> problems = new ArrayList<>();
        Map<String, Object> file = Yaml.parse(text);
        List<?> all = list(file, "updates");
        checkTheUpdatesOfTheWebsite(problems, file, all);
        List<?> updates =
                all.stream().filter(update -> !belongsToTheWebsite(update)).toList();
        require(
                problems,
                updates.stream()
                        .map(update -> value(update, "package-ecosystem"))
                        .toList()
                        .equals(List.of("maven", "github-actions")),
                "it does not cover Maven and GitHub Actions, each of them once");
        for (Object update : updates) {
            String name = value(update, "package-ecosystem") + ": ";
            boolean actions = name.startsWith("github-actions");
            // Dependabot looks for workflows in `.github/workflows` only for the folder `/`.
            String folders = actions ? "directories" : "directory";
            // Others can hold back updates without a word, such as `allow` or a limit of 0 pull requests.
            require(
                    problems,
                    Set.of("package-ecosystem", folders, "schedule", "cooldown", "groups", "ignore")
                            .containsAll(((Map<?, ?>) update).keySet()),
                    name + "an entry is not known here");
            require(
                    problems,
                    actions
                            ? list(update, folders).equals(List.of("/", "/docs/examples"))
                            : value(update, folders).equals("/"),
                    name + "it reads other folders");
            require(problems, map(update, "schedule").equals(Map.of("interval", "weekly")), name + "it is not weekly");
            require(
                    problems,
                    map(update, "cooldown").equals(Map.of("default-days", "7")),
                    name + "a version does not wait for 7 days");
            List<Object> groups = List.copyOf(map(update, "groups").values());
            require(
                    problems,
                    !groups.isEmpty()
                            && groups.get(0)
                                    .equals(Map.of(
                                            "applies-to",
                                            "version-updates",
                                            "patterns",
                                            List.of("*"),
                                            "update-types",
                                            List.of("minor", "patch"))),
                    name + "there is no first group for all minor and patch versions");
            // Without the second group, each folder would get a pull request of its own for the same action.
            Object major = Map.of(
                    "applies-to",
                    "version-updates",
                    "group-by",
                    "dependency-name",
                    "patterns",
                    List.of("*"),
                    "update-types",
                    List.of("major"));
            require(
                    problems,
                    groups.stream().skip(1).toList().equals(actions ? List.of(major) : List.of()),
                    name + "the major versions do not come alone, one pull request for each name");
            for (Object rule : list(update, "ignore")) {
                // A name alone or a range of versions also holds back security updates.
                require(
                        problems,
                        !list(rule, "update-types").isEmpty()
                                        && value(rule, "versions").equals("")
                                || isListOfExactVersions(list(rule, "versions")),
                        name + "the rule for " + value(rule, "dependency-name") + " also ignores security updates");
            }
        }
        require(
                problems,
                updates.stream()
                        .filter(update -> value(update, "package-ecosystem").equals("maven"))
                        .flatMap(update -> list(update, "ignore").stream())
                        .anyMatch(Map.of(
                                "dependency-name",
                                "org.apache.maven:*",
                                "update-types",
                                List.of(
                                        "version-update:semver-major",
                                        "version-update:semver-minor",
                                        "version-update:semver-patch"))::equals),
                "it proposes to raise the oldest supported version of Maven");
        return problems;
    }

    private static boolean belongsToTheWebsite(Object update) {
        return texts(update).anyMatch(text -> text.contains(WEBSITE));
    }

    /**
     * 004, R13: one pull request in a week for the tool of the website, its Mermaid and its container image. Everything
     * is fixed, because another entry can hold back updates without a word.
     */
    private static void checkTheUpdatesOfTheWebsite(List<String> problems, Map<String, Object> file, List<?> updates) {
        require(
                problems,
                map(file, "multi-ecosystem-groups")
                        .equals(Map.of(WEBSITE, Map.of("schedule", Map.of("interval", "weekly")))),
                WEBSITE + ": there is not one weekly group");
        List<?> found =
                updates.stream().filter(WorkflowRulesTest::belongsToTheWebsite).toList();
        require(
                problems,
                found.stream()
                        .map(update -> value(update, "package-ecosystem"))
                        .toList()
                        .equals(List.of("pip", "npm", "docker")),
                WEBSITE + ": it does not cover pip, npm and docker, each of them once");
        for (Object update : found) {
            Map<String, Object> right = new HashMap<>(Map.of(
                    "package-ecosystem",
                    value(update, "package-ecosystem"),
                    "directory",
                    "/website",
                    "patterns",
                    List.of("*"),
                    "multi-ecosystem-group",
                    WEBSITE,
                    "cooldown",
                    Map.of("default-days", "7")));
            if (value(update, "package-ecosystem").equals("npm")) {
                // The theme does not support a new major version by itself. Security updates still come.
                right.put(
                        "ignore",
                        List.of(Map.of(
                                "dependency-name", "mermaid", "update-types", List.of("version-update:semver-major"))));
            }
            require(
                    problems,
                    update.equals(right),
                    WEBSITE + ": the entry for " + value(update, "package-ecosystem") + " is not the fixed one");
        }
    }

    private static boolean isListOfExactVersions(List<?> versions) {
        return !versions.isEmpty()
                && versions.stream().allMatch(version -> version.toString().matches("(?i)\\d+([.-](?!x\\b)\\w+)*"));
    }

    private static void require(List<String> problems, boolean condition, String problem) {
        if (!condition) {
            problems.add(problem);
        }
    }

    /** The rest of this class shows that the rules find each mistake. */
    private static final String EXAMPLE = """
            name: Example
            on:
              pull_request:
            permissions: {}
            cache-mode: none
            defaults:
              run:
                shell: bash
            jobs:
              build:
                name: Build
                runs-on: ubuntu-latest
                timeout-minutes: 5
                permissions:
                  contents: read # check out the source
                steps:
                  - name: Check out
                    uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1
                    with:
                      persist-credentials: false
                  - name: Build
                    env:
                      NAME: ${{ github.ref_name }}
                    run: |
                      commit=$(git rev-parse "$NAME")
                      echo "$((1 + 1)) $commit"
            """;

    private static final String CI = """
            on:
              pull_request:
              push:
                branches: [main]
            permissions: {}
            cache-mode: none
            defaults:
              run:
                shell: bash
            jobs:
              verify:
                name: Java 17
                timeout-minutes: 15
                permissions: {}
              workflows:
                name: Workflow files
                timeout-minutes: 15
                permissions: {}
              website:
                name: Website
                timeout-minutes: 15
                permissions:
                  contents: read # check out the source
                steps:
                  - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1
                    with:
                      persist-credentials: false
                  - run: python3 -m unittest discover --start-directory website/tests
                  - run: |
                      python3 website/website.py build
                      python3 website/website.py check target/website/files
                  - if: ${{ !cancelled() }}
                    run: |
                      python3 website/website.py build --rehearse-release
                      python3 website/website.py check target/website/files
                  - if: ${{ failure() }}
                    uses: actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9 # v7.0.2
              required:
                name: All checks passed
                if: ${{ always() }}
                needs: [verify, workflows, website]
                timeout-minutes: 5
                permissions: {}
                steps:
                  - env:
                      RESULTS: ${{ join(needs.*.result, ' ') }}
                    run: test "$RESULTS" = "success success success"
              snapshot:
                name: SNAPSHOT version
                needs: required
                if: ${{ github.event_name == 'push' && github.ref == 'refs/heads/main' }}
                runs-on: ubuntu-latest
                timeout-minutes: 5
                permissions:
                  packages: write # store the files
                steps:
                  - uses: actions/setup-java@d1374f8ac74474200d16ef8ecee22c7ae7a51880 # v6.3.0
                  - run: echo install
                  - uses: actions/download-artifact@9000827ccba6bdab643e8b6fd33ac0654aef8333 # v8.0.2
                  - env:
                      GITHUB_TOKEN: ${{ github.token }}
                    run: |
                      mvn --batch-mode --settings "$RUNNER_TEMP/settings.xml" \\
                        org.apache.maven.plugins:maven-deploy-plugin:3.2.0:deploy-file \\
                        -DrepositoryId=github
            """;

    /** The right content of {@code dependency-graph.yml}. */
    private static final String DEPENDENCY_GRAPH = """
            name: Dependency graph
            on:
              push:
                branches: [main]
            permissions: {}
            cache-mode: none
            concurrency:
              group: ${{ github.workflow }}
            jobs:
              submit:
                name: Report the dependencies
                runs-on: ubuntu-latest
                timeout-minutes: 15
                permissions:
                  contents: write # GitHub accepts the list of dependencies with no smaller right
                steps:
                  - name: Check out the source
                    uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1
                    with:
                      persist-credentials: false
                  - name: Report the dependencies of Maven
                    uses: advanced-security/maven-dependency-submission-action@a64327a7329c9939cf675e458452febe1894a70c # v6.0.1
            """;

    private static final String UPDATES = """
            version: 2
            multi-ecosystem-groups:
              website:
                schedule:
                  interval: weekly
            updates:
              - package-ecosystem: maven
                directory: /
                schedule:
                  interval: weekly
                cooldown:
                  default-days: 7
                groups:
                  maven:
                    applies-to: version-updates
                    patterns: ["*"]
                    update-types: [minor, patch]
                ignore:
                  - dependency-name: "org.apache.maven:*"
                    update-types:
                      - version-update:semver-major
                      - version-update:semver-minor
                      - version-update:semver-patch
                  - dependency-name: "org.example:broken"
                    versions: ["2.1.0", "2.2.0-beta.1"]
              - package-ecosystem: github-actions
                directories: [/, /docs/examples]
                schedule:
                  interval: weekly
                cooldown:
                  default-days: 7
                groups:
                  actions:
                    applies-to: version-updates
                    patterns: ["*"]
                    update-types: [minor, patch]
                  actions-major:
                    applies-to: version-updates
                    group-by: dependency-name
                    patterns: ["*"]
                    update-types: [major]
              - package-ecosystem: pip
                directory: /website
                patterns: ["*"]
                multi-ecosystem-group: website
                cooldown:
                  default-days: 7
              - package-ecosystem: npm
                directory: /website
                patterns: ["*"]
                multi-ecosystem-group: website
                cooldown:
                  default-days: 7
                ignore:
                  - dependency-name: mermaid
                    update-types: [version-update:semver-major]
              - package-ecosystem: docker
                directory: /website
                patterns: ["*"]
                multi-ecosystem-group: website
                cooldown:
                  default-days: 7
            """;

    @Test
    void acceptsTheRightFiles() {
        assertEquals(List.of(), problems("example.yml", EXAMPLE));
        assertEquals(List.of(), problems("ci.yml", CI));
        assertEquals(List.of(), problems("dependency-graph.yml", DEPENDENCY_GRAPH));
        assertEquals(List.of(), problemsOfTheUpdates(UPDATES));
    }

    @Test
    void acceptsANewVersionOfAnActionInTheListOfDependencies() {
        String newer = DEPENDENCY_GRAPH
                .replace("a64327a7329c9939cf675e458452febe1894a70c # v6.0.1", "a".repeat(40) + " # v7")
                .replace("name: Dependency graph", "# Another comment\nname: Dependency graph");

        assertEquals(List.of(), problems("dependency-graph.yml", newer));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "actions/checkout@v7.0.1 # v7.0.1",
                "actions/checkout@3d3c42e # v7.0.1",
                "actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1",
                "actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # the newest version",
                "./.github/actions/checkout",
                "docker://example.org/checkout:7"
            })
    void refusesAnActionThatIsNotPinned(String action) {
        String harmed = harm(EXAMPLE, "actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1", action);

        assertEquals(
                List.of("example.yml: line 18: the action is not pinned to a full commit SHA with its version in a"
                        + " comment"),
                problems("example.yml", harmed));
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            permissions: {}               | permissions: read-all         | the workflow has rights
            permissions: {}               | name-2: b                     | the workflow has rights
            cache-mode: none              | name-2: b                     | cache-mode is not none
            pull_request:                 | pull_request_target:          | the trigger pull_request_target is forbidden
            pull_request:                 | workflow_run:                 | the trigger workflow_run is forbidden
            pull_request:                 | issue_comment:                | the trigger issue_comment is forbidden
            timeout-minutes: 5            | name-2: b                     | job build: it has no time limit
            timeout-minutes: 5            | timeout-minutes: ${{ vars.A }} | job build: it has no time limit
            ' # check out the source'     | ''                            | line 15: no comment explains this right
            contents: read #              | contents: write #             | job build: it has a right to write or id-token
            contents: read #              | id-token: write #             | job build: it has a right to write or id-token
            contents: read #              | id-token: read #              | job build: it has a right to write or id-token
            github.ref_name               | secrets.TOKEN                 | it uses a secret
            github.ref_name               | Secrets['TOKEN']              | it uses a secret
            github.ref_name               | toJSON(secrets)               | it uses a secret
            persist-credentials: false    | persist-credentials: true     | job build: Check out: persist-credentials is not false
            persist-credentials: false    | ref: main                     | job build: Check out: persist-credentials is not false
            persist-credentials: false    | run-id: 1                     | it takes an artifact of another run,job build: Check out: persist-credentials is not false
            git rev-parse "$NAME"         | gh run download 1             | it takes an artifact of another run
            shell: bash                   | shell: sh                     | job build: Build: the shell is not the default bash
            '    env:'                    | '    shell: bash {0}\n        env:' | job build: Build: the shell is not the default bash
            git rev-parse "$NAME"         | git rev-parse ${{ github.ref }} | job build: Build: a command contains an expression
            commit=$(                     | export commit=$(              | job build: Build: the output of a script is not taken with an assignment on a line of its own
            $((1 + 1))                    | $(git log)                    | job build: Build: the output of a script is not taken with an assignment on a line of its own
            $((1 + 1))                    | `git log`                     | job build: Build: the output of a script is not taken with an assignment on a line of its own
            git rev-parse "$NAME"         | git rev-parse "$(git log)"    | job build: Build: the output of a script is not taken with an assignment on a line of its own
            echo "$((1 + 1)) $commit"     | cat <(git log)                | job build: Build: the output of a script is not taken with an assignment on a line of its own
            name: Example                 | name: {a: b}                  | line 1: no simple text
            """)
    void refusesAWorkflowThatBreaksARule(String right, String wrong, String problems) {
        List<String> expected =
                Stream.of(problems.split(",")).map("example.yml: "::concat).toList();

        assertEquals(expected, problems("example.yml", harm(EXAMPLE, right, wrong)));
    }

    @Test
    void refusesAJobWithoutRights() {
        String harmed = harm(EXAMPLE, "    permissions:\n      contents: read # check out the source\n", "");

        assertEquals(List.of("example.yml: job build: it does not name its rights"), problems("example.yml", harmed));
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            if: ${{ always() }}            | if: ${{ !cancelled() }}       | job required: it does not always run
            if: ${{ always() }}            | name-2: b                     | job required: it does not always run
            needs: [verify, workflows, website] | needs: [verify, workflows]    | job required: it does not need every other job
            needs: [verify, workflows, website] | name-2: b                     | job required: it does not need every other job
            "success success success"      | "success success"             | job required: it accepts another result than success success success
            "success success success"      | ""                            | job required: it accepts another result than success success success
            "success success success"      | "success success skipped"     | job required: it accepts another result than success success success
            "success success success"      | "success success cancelled"   | job required: it accepts another result than success success success
            needs.*.result                 | needs.verify.result           | job required: it accepts another result than success success success
            'run: test "$RESULTS" = "success success success"' | 'run: for r in $RESULTS; do test $r = success; done' | job required: it accepts another result than success success success
            'name: Java 17'                | 'continue-on-error: true'     | a check that fails counts as passed
            All checks passed              | Checks                        | there is not exactly one job All checks passed
            '  pull_request:'              | '  workflow_dispatch:'        | it does not check every pull request and every change on main
            branches: [main]               | branches: [release]           | it does not check every pull request and every change on main
            '  pull_request:'              | '  pull_request:\n    paths: [src]' | it does not check every pull request and every change on main
            """)
    void refusesChecksThatLetAFailurePass(String right, String wrong, String problem) {
        assertEquals(List.of("ci.yml: " + problem), problems("ci.yml", harm(CI, right, wrong)));
    }

    /** 004, FR-026. */
    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            'contents: read # check'       | 'contents: read # check\n      packages: read # x' | it has other rights
            '  website:\n    name: Website\n' | '  website:\n    name: Website\n    if: ${{ github.event_name == ''push'' }}\n' | it does not always run
            'build --rehearse-release'     | build                         | it runs other commands
            discover --start-directory website/tests | --version           | it runs other commands
            '  - run: python3 -m unittest' | '  - run: curl https://example.org\n      - run: python3 -m unittest' | it runs other commands
            actions/upload-artifact@       | actions/cache@                | it uses other actions
            '  - if: ${{ !cancelled() }}'  | '  - env:\n          A: ${{ github.token }}\n        if: ${{ !cancelled() }}' | a step has a token or a variable
            """)
    void refusesAJobForTheWebsiteThatChecksLessOrCanDoMore(String right, String wrong, String problem) {
        List<String> problems = problems("ci.yml", harm(CI, right, wrong));

        assertTrue(problems.contains("ci.yml: job website: " + problem), problems.toString());
    }

    @Test
    void refusesChecksWithoutTheWebsite() {
        String harmed = harm(CI, "  website:\n", "  other:\n").replace("workflows, website]", "workflows, other]");

        assertEquals(List.of("ci.yml: there is no job website"), problems("ci.yml", harmed));
    }

    /** 004, FR-033 and FR-036. */
    private static final String SITE = """
            name: Website
            on:
              workflow_run:
                workflows: [Release]
                types: [completed]
                branches: [main]
            permissions: {}
            cache-mode: none
            jobs:
              build:
                timeout-minutes: 5
                permissions:
                  contents: read # check out the source
              publish:
                timeout-minutes: 5
                permissions:
                  pages: write # publish
                  id-token: write # GitHub Pages demands it
            """;

    @Test
    void onlyTheWebsiteMayStartAfterAReleaseAndPublish() {
        assertEquals(List.of(), problems("website.yml", SITE));
        assertEquals(
                List.of(
                        "other.yml: the trigger workflow_run is forbidden",
                        "other.yml: job publish: it has a right to write or id-token"),
                problems("other.yml", SITE));
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            workflows: [Release]           | workflows: [Release, CI]      | the trigger workflow_run is forbidden
            workflows: [Release]           | workflows: [Other]            | the trigger workflow_run is forbidden
            types: [completed]             | types: [requested]            | the trigger workflow_run is forbidden
            '    branches: [main]\n'       | ''                            | the trigger workflow_run is forbidden
            '  workflow_run:'              | '  pull_request_target:\n  workflow_run:' | the trigger pull_request_target is forbidden
            contents: read                 | id-token: write               | job build: it has a right to write or id-token
            contents: read                 | pages: write                  | job build: it has a right to write or id-token
            'name: Website'                | 'name: Website ${{ secrets.TOKEN }}' | it uses a secret
            """)
    void refusesAWebsiteThatCanDoMore(String right, String wrong, String problem) {
        assertEquals(List.of("website.yml: " + problem), problems("website.yml", harm(SITE, right, wrong)));
    }

    /** 002, FR-010 and FR-021. */
    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            'needs: required'              | 'needs: verify'               | it does not wait for all checks
            'needs: required'              | 'needs: [verify, workflows]'  | it does not wait for all checks
            github.event_name == 'push' && | ''                            | it runs for something else than a change on main
            github.event_name == 'push' && | always() &&                   | it runs for something else than a change on main
            packages: write #              | contents: write #             | it has other rights
            '  packages: write #'          | '  id-token: write # a\n      packages: write #' | it has other rights
            actions/setup-java@            | actions/checkout@             | it has other steps
            echo install                   | 'echo "$GITHUB_TOKEN"'        | another step has the token
            '- run: echo install'          | '- env:\n          A: ${{ github.token }}\n        run: echo' | another step has the token
            :deploy-file                   | :deploy                       | Maven does something else than to store files
            -DrepositoryId=github          | '-DrepositoryId=github\n          mvn verify' | Maven does something else than to store files
            '    needs: required'          | '    needs: required\n    container: example.org/a' | an entry is missing or not known here
            """)
    void refusesASnapshotJobThatCouldDoMore(String right, String wrong, String problem) {
        List<String> problems = problems("ci.yml", harm(CI, right, wrong));

        assertTrue(problems.contains("ci.yml: job snapshot: " + problem), problems.toString());
    }

    /** The exception belongs to the name of the file. */
    @Test
    void refusesTheSnapshotJobInAnotherFile() {
        assertEquals(
                List.of("other.yml: job snapshot: it has a right to write or id-token"), problems("other.yml", CI));
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            '  push:'                      | '  pull_request:\n  push:'
            '  push:'                      | '  workflow_dispatch:\n  push:'
            branches: [main]               | branches: [main, dev]
            '    branches: [main]'         | '    tags: ["*"]'
            '  contents: write'            | '  packages: write # a reason\n      contents: write'
            '  contents: write'            | '  id-token: write # a reason\n      contents: write'
            '    runs-on: ubuntu-latest'   | '    runs-on: self-hosted'
            '    runs-on: ubuntu-latest'   | '    runs-on: ubuntu-latest\n    container: example.org/a:1'
            '    runs-on: ubuntu-latest'   | '    runs-on: ubuntu-latest\n    if: ${{ always() }}'
            '    runs-on: ubuntu-latest'   | '    runs-on: ubuntu-latest\n    env:\n      MAVEN_ARGS: -X'
            'permissions: {}'              | 'permissions: {}\nenv:\n  MAVEN_OPTS: ${{ secrets.TOKEN }}'
            'jobs:'                        | 'jobs:\n  other:\n    timeout-minutes: 1\n    permissions: {}'
            '    steps:'                   | '    steps:\n      - name: A step\n        uses: a/b@aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa # v1'
            advanced-security/             | example/
            '      persist-credentials: false' | '      persist-credentials: false\n          ref: dev'
            '- name: Report the'           | '- if: ${{ always() }}\n        name: Report the'
            '- name: Report the'           | '- with:\n          directory: src\n        name: Report the'
            timeout-minutes: 15            | timeout-minutes: 60
            """)
    void refusesEveryChangeNextToTheRightToWrite(String right, String wrong) {
        assertEquals(
                List.of("dependency-graph.yml: it differs from the only workflow outside of release.yml that may"
                        + " have contents: write"),
                problems("dependency-graph.yml", harm(DEPENDENCY_GRAPH, right, wrong)));
    }

    /** The exception belongs to the name of the file. */
    @Test
    void refusesTheListOfDependenciesUnderAnotherName() {
        assertEquals(
                List.of("graph.yml: job submit: it has a right to write or id-token"),
                problems("graph.yml", DEPENDENCY_GRAPH));
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            package-ecosystem: maven       | package-ecosystem: npm        | it does not cover Maven and GitHub Actions, each of them once;it proposes to raise the oldest supported version of Maven
            'directory: /\n    schedule:\n      interval: weekly' | 'directory: /\n    schedule:\n      interval: monthly' | maven: it is not weekly
            default-days: 7                | default-days: 3               | maven: a version does not wait for 7 days
            default-days: 7                | 'default-days: 7\n      semver-major-days: 30' | maven: a version does not wait for 7 days
            '    directory: /'             | '    directory: /src'         | maven: it reads other folders
            '    directory: /'             | '    directory: /\n    open-pull-requests-limit: 0' | maven: an entry is not known here
            applies-to: version-updates    | applies-to: security-updates  | maven: there is no first group for all minor and patch versions
            patterns: ["*"]                | patterns: ["org.*"]           | maven: there is no first group for all minor and patch versions
            update-types: [minor, patch]   | update-types: [major, minor, patch] | maven: there is no first group for all minor and patch versions
            'directories: [/, /docs/examples]' | 'directories: [/]'      | github-actions: it reads other folders
            'directories: [/, /docs/examples]' | 'directory: /'          | github-actions: an entry is not known here;github-actions: it reads other folders
            '        group-by: dependency-name\n' | ''                    | github-actions: the major versions do not come alone, one pull request for each name
            update-types: [major]          | update-types: [major, minor] | github-actions: the major versions do not come alone, one pull request for each name
            '    ignore:\n'                | '      maven-major:\n        update-types: [major]\n    ignore:\n' | maven: the major versions do not come alone, one pull request for each name
            '          - version-update:semver-minor\n' | ''             | it proposes to raise the oldest supported version of Maven
            versions: ["2.1.0", "2.2.0-beta.1"] | versions: ["2.x"]        | maven: the rule for org.example:broken also ignores security updates
            versions: ["2.1.0", "2.2.0-beta.1"] | 'versions:\\n          - "[2,)"' | maven: the rule for org.example:broken also ignores security updates
            versions: ["2.1.0", "2.2.0-beta.1"] | versions: [">= 2.1.0"]   | maven: the rule for org.example:broken also ignores security updates
            '        versions: ["2.1.0", "2.2.0-beta.1"]\n' | ''          | maven: the rule for org.example:broken also ignores security updates
            versions: ["2.1.0", "2.2.0-beta.1"] | 'versions: ["2.x"]\n        update-types: [minor]' | maven: the rule for org.example:broken also ignores security updates
            'website:\n    schedule:\n      interval: weekly' | 'website:\n    schedule:\n      interval: monthly' | website: there is not one weekly group
            'website:\n    schedule:'      | 'site:\n    schedule:'        | website: there is not one weekly group
            package-ecosystem: pip         | package-ecosystem: uv         | website: it does not cover pip, npm and docker, each of them once
            'pip\n    directory: /website\n    patterns: ["*"]' | 'pip\n    directory: /website\n    patterns: ["zensical"]' | website: the entry for pip is not the fixed one
            'docker\n    directory: /website\n' | 'docker\n    directory: /website\n    open-pull-requests-limit: 0\n' | website: the entry for docker is not the fixed one
            [version-update:semver-major]  | [version-update:semver-major, version-update:semver-minor] | website: the entry for npm is not the fixed one
            '\n        update-types: [version-update:semver-major]' | '' | website: the entry for npm is not the fixed one
            """)
    void refusesUpdatesThatBreakARule(String right, String wrong, String problems) {
        assertEquals(List.of(problems.split(";")), problemsOfTheUpdates(harm(UPDATES, right, wrong)));
    }

    /** Replaces the first place in which the right text stands. */
    static String harm(String text, String right, String wrong) {
        String unescaped = right.replace("\\n", "\n");
        assertTrue(text.contains(unescaped), right);
        int start = text.indexOf(unescaped);
        return text.substring(0, start) + wrong.replace("\\n", "\n") + text.substring(start + unescaped.length());
    }
}
