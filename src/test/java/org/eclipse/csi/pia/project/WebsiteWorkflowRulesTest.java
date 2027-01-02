package org.eclipse.csi.pia.project;

import static org.eclipse.csi.pia.project.WorkflowRulesTest.harm;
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
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * The rules for {@code website.yml}: publication.md of specification 004. They come on top of those for every workflow.
 * {@link WebsitePublicationTest} shows what the steps of the job {@code publish} do.
 */
class WebsiteWorkflowRulesTest {
    private static final Path FILE = Path.of(".github/workflows/website.yml");
    private static final String PUBLISH = "publish";

    /**
     * FR-036, FC-13 and FC-41: everything that can have an influence on the job with the identity token. Only the
     * version of the action can be different.
     */
    private static final String FIXED = """
            name: Website
            on:
              push:
                branches: [main]
              workflow_run:
                workflows: [Release]
                types: [completed]
                branches: [main]
            permissions: {}
            cache-mode: none
            concurrency:
              group: website
              cancel-in-progress: false
              queue: max
            defaults:
              run:
                shell: bash
            jobs:
              publish:
                name: Publish the checked files
                needs: [state, check]
                runs-on: ubuntu-latest
                timeout-minutes: 15
                environment: github-pages
                permissions:
                  contents: read # the newest commit and the tag
                  actions: read # the checksum of the archive
                  pages: write # publish
                  id-token: write # GitHub Pages demands it
                steps:
                  - name: Stop if something has changed since the check
                    id: compare
                    env:
                      GH_TOKEN: ${{ github.token }}
                      COMMIT: ${{ fromJSON(needs.state.outputs.state).commit }}
                      RELEASE: ${{ fromJSON(needs.state.outputs.state).release }}
                      RELEASE_COMMIT: ${{ fromJSON(needs.state.outputs.state).releaseCommit }}
                      VERSIONS: ${{ fromJSON(needs.state.outputs.state).versions }}
                      NAME: ${{ needs.check.outputs.name }}
                      CHECKSUM: ${{ needs.check.outputs.checksum }}
                    run: |
                      stop() {
                        echo "::error title=Nothing was published::$1"
                        exit 1
                      }
                      outdated() {
                        echo "::notice title=Nothing was published::$1"
                        exit 0
                      }
                      [[ "$COMMIT $VERSIONS $CHECKSUM" =~ ^[0-9a-f]{40}\\ [0-9a-f]{64}\\ [0-9a-f]{64}$ ]] ||
                        stop "The state or the checksum of the files is missing."

                      newest=$(gh api "repos/$GITHUB_REPOSITORY/git/ref/heads/main" --jq .object.sha)
                      [[ "$newest" =~ ^[0-9a-f]{40}$ ]] || stop "GitHub does not name the newest commit of main."
                      [ "$newest" = "$COMMIT" ] ||
                        outdated "The branch main has the newer commit $newest. Its own run publishes the site."

                      curl --silent --show-error --proto '=https' --max-time 60 --retry 3 \\
                        --output "$RUNNER_TEMP/list.xml" --write-out '%{http_code}' \\
                        https://repo1.maven.org/maven2/org/eclipse/csi/pia-maven-plugin/maven-metadata.xml \\
                        > "$RUNNER_TEMP/status"
                      status=$(cat "$RUNNER_TEMP/status")
                      case $status in
                        200)
                          grep --quiet '</metadata>' "$RUNNER_TEMP/list.xml" ||
                            stop "Maven Central gave only a part of the list of versions."
                          grep --only-matching '<version>[^<]*' "$RUNNER_TEMP/list.xml" > "$RUNNER_TEMP/all" ||
                            stop "Maven Central gave a list without versions."
                          ;;
                        404) : > "$RUNNER_TEMP/all" ;;
                        *) stop "Maven Central answered $status." ;;
                      esac
                      number='(0|[1-9][0-9]*)'
                      sed --quiet --regexp-extended "s/^<version>//; /^$number\\.$number\\.$number$/p" \\
                        "$RUNNER_TEMP/all" | LC_ALL=C sort --unique > "$RUNNER_TEMP/versions"
                      checksum=$(sha256sum < "$RUNNER_TEMP/versions")
                      [ "${checksum%% *}" = "$VERSIONS" ] ||
                        outdated "Maven Central has other versions than at the start. The run after the release publishes the site."

                      if [ -n "$RELEASE" ]; then
                        tagged=$(gh api "repos/$GITHUB_REPOSITORY/commits/tags/v$RELEASE" --jq .sha)
                        [[ -n "$tagged" && "$tagged" = "$RELEASE_COMMIT" ]] ||
                          stop "The tag v$RELEASE no longer leads to $RELEASE_COMMIT. docs/release.md says how to put it back."
                      fi

                      gh api "repos/$GITHUB_REPOSITORY/actions/runs/$GITHUB_RUN_ID/artifacts?name=$NAME" \\
                        --jq '[.total_count, .artifacts[].id, .artifacts[].digest] | join(" ")' \\
                        > "$RUNNER_TEMP/stored"
                      stored=$(cat "$RUNNER_TEMP/stored")
                      [[ "$stored" =~ ^1\\ [0-9]+\\ sha256:$CHECKSUM$ ]] ||
                        stop "GitHub does not have exactly the archive that the job check has stored."
                      echo "stored=$stored" >> "$GITHUB_OUTPUT"
                  - name: Publish
                    if: ${{ steps.compare.outputs.stored != '' }}
                    uses: actions/deploy-pages@368f82528645a54fb793d4d04e342629a3f51346 # v5.0.1
                    with:
                      artifact_name: ${{ needs.check.outputs.name }}
                  - name: Stop if the archive was replaced
                    if: ${{ !cancelled() && steps.compare.outputs.stored != '' }}
                    env:
                      GH_TOKEN: ${{ github.token }}
                      NAME: ${{ needs.check.outputs.name }}
                      STORED: ${{ steps.compare.outputs.stored }}
                    run: |
                      if ! gh api "repos/$GITHUB_REPOSITORY/actions/runs/$GITHUB_RUN_ID/artifacts?name=$NAME" \\
                        --jq '[.total_count, .artifacts[].id, .artifacts[].digest] | join(" ")' \\
                        > "$RUNNER_TEMP/again"; then
                        echo "::error title=Result unknown::GitHub does not say whether the archive is still the checked one. docs/maintaining.md says what to do."
                        exit 1
                      fi
                      again=$(cat "$RUNNER_TEMP/again")
                      if [ "$again" != "$STORED" ]; then
                        echo "::error title=Turn GitHub Pages off now::The archive was replaced after the check. docs/maintaining.md says what to do."
                        exit 1
                      fi
            """;

    private static final Map<String, Map<String, String>> RIGHTS = Map.of(
            "state", Map.of("contents", "read", "pages", "read", "actions", "read"),
            "build", Map.of("contents", "read"),
            "check", Map.of("contents", "read"));

    private static final Map<String, Object> NEEDS =
            Map.of("state", "", "build", "state", "check", List.of("state", "build"));

    /** FC-39: what GitHub says about the other run decides only whether this one begins. */
    private static final Map<String, String> CONDITIONS = Map.of(
            "state",
            "${{ github.event_name == 'push' || (github.event.workflow_run.conclusion == 'success' &&"
                    + " github.event.workflow_run.event == 'workflow_dispatch' &&"
                    + " github.event.workflow_run.head_repository.full_name == github.repository &&"
                    + " github.event.workflow_run.path == '.github/workflows/release.yml') }}",
            "build",
            "${{ needs.state.outputs.state != '' }}",
            "check",
            "");

    private static final String STATE = "printf '%s\\n' \"$STATE\" > \"$RUNNER_TEMP/state.json\"\n";

    /** All commands outside of {@code publish}. FC-02: each run finds the release by itself. */
    private static final Map<String, List<String>> COMMANDS = Map.of(
            "state",
            List.of("""
                    python3 website/website.py state --wait "$WAIT"
                    if [ -f target/website/state.json ]; then
                      state=$(jq --compact-output . target/website/state.json)
                      echo "state=$state" >> "$GITHUB_OUTPUT"
                    fi
                    """),
            "build",
            List.of(STATE + "python3 website/website.py build --state \"$RUNNER_TEMP/state.json\"\n"),
            "check",
            List.of(
                    STATE
                            + "python3 website/website.py check \"$RUNNER_TEMP/files\" --state"
                            + " \"$RUNNER_TEMP/state.json\"\n",
                    """
                    tar --create --file "$RUNNER_TEMP/artifact.tar" --directory "$RUNNER_TEMP/files" \\
                      --mode=u=rwX,go=rX .
                    """));

    private static final Map<String, List<String>> ACTIONS = Map.of(
            "state", List.of("actions/checkout"),
            "build", List.of("actions/checkout", "actions/upload-artifact"),
            "check", List.of("actions/checkout", "actions/download-artifact", "actions/upload-artifact"));

    /** What the jobs hand over. An artifact goes on by its number or its checksum, never by its name alone. */
    private static final Map<String, Map<String, String>> OUTPUTS = Map.of(
            "state", Map.of("state", "${{ steps.find.outputs.state }}"),
            "build", Map.of("files", "${{ steps.keep.outputs.artifact-id }}"),
            "check",
                    Map.of(
                            "name", "github-pages-${{ github.run_attempt }}",
                            "checksum", "${{ steps.keep.outputs.artifact-digest }}"));

    private static String text;

    @BeforeAll
    static void readTheFile() throws IOException {
        text = Files.readString(FILE);
    }

    @Test
    void theWebsiteFollowsTheRules() {
        assertEquals(List.of(), problems(text));
    }

    @Test
    void acceptsANewVersionOfTheAction() {
        String newer = text.replace("368f82528645a54fb793d4d04e342629a3f51346 # v5.0.1", "a".repeat(40) + " # v6");

        assertTrue(!newer.equals(text));
        assertEquals(List.of(), problems(newer));
    }

    private static List<String> problems(String text) {
        List<String> problems = new ArrayList<>();
        Map<String, Object> workflow = new LinkedHashMap<>(Yaml.parse(withoutVersions(text)));
        Map<String, Object> jobs = map(workflow, "jobs");
        Map<String, Object> fixed = new LinkedHashMap<>(Yaml.parse(withoutVersions(FIXED)));
        Map<String, Object> publish = map(map(fixed, "jobs"), PUBLISH);
        workflow.remove("jobs");
        fixed.remove("jobs");
        compare(problems, "above the jobs: ", fixed, workflow);
        if (!jobs.keySet().equals(Set.of("state", "build", "check", PUBLISH))) {
            problems.add("the jobs are not the four of the contract");
            return problems;
        }
        compare(problems, "job publish: ", publish, map(jobs, PUBLISH));
        RIGHTS.keySet().stream().sorted().forEach(id -> checkJob(problems, id, map(jobs, id)));
        return problems;
    }

    private static String withoutVersions(String text) {
        return text.replaceAll("@[0-9a-f]{40}\\b", "");
    }

    /** Names each entry that is not as in the fixed text. */
    private static void compare(
            List<String> problems, String place, Map<String, Object> right, Map<String, Object> found) {
        Set<String> names = new TreeSet<>(right.keySet());
        names.addAll(found.keySet());
        for (String name : names) {
            if (!Objects.equals(right.get(name), found.get(name))) {
                problems.add(place + "the entry " + name + " is not the fixed one");
            }
        }
    }

    private static void checkJob(List<String> problems, String id, Map<String, Object> job) {
        String name = "job " + id + ": ";
        List<?> steps = list(job, "steps");
        require(problems, map(job, "permissions").equals(RIGHTS.get(id)), name + "it has other rights");
        require(problems, value(job, "needs").equals(NEEDS.get(id)), name + "it waits for other jobs");
        require(problems, value(job, "if").equals(CONDITIONS.get(id)), name + "it has another condition");
        require(problems, value(job, "runs-on").equals("ubuntu-latest"), name + "it runs on another machine");
        require(problems, map(job, "outputs").equals(OUTPUTS.get(id)), name + "it hands over something else");
        require(
                problems,
                Set.of("name", "needs", "if", "runs-on", "timeout-minutes", "permissions", "outputs", "steps")
                        .containsAll(job.keySet()),
                name + "it has an entry that is not known here");
        // FR-021: no step goes on after a failure, and none is left out.
        require(
                problems,
                steps.stream()
                        .allMatch(step -> value(step, "if").equals("")
                                && value(step, "continue-on-error").equals("")),
                name + "a failure does not stop it, or a step can be left out");
        require(
                problems,
                steps.stream()
                        .map(step -> value(step, "run").toString())
                        .filter(run -> !run.isEmpty())
                        .toList()
                        .equals(COMMANDS.get(id)),
                name + "it runs other commands");
        require(
                problems,
                steps.stream()
                        .map(step -> value(step, "uses").toString())
                        .filter(action -> !action.isEmpty())
                        .toList()
                        .equals(ACTIONS.get(id)),
                name + "it uses other actions");
        require(
                problems,
                texts(job)
                        .filter(text -> text.matches("(?is).*\\b(github\\.token|secrets|toJSON)\\b.*"))
                        .toList()
                        .equals(id.equals("state") ? List.of("${{ github.token }}") : List.of()),
                name + "it has another token");
        steps.forEach(step -> checkOptions(problems, id, name + value(step, "name") + ": ", step));
    }

    private static void checkOptions(List<String> problems, String id, String name, Object step) {
        String action = value(step, "uses").toString();
        Map<String, Object> options = map(step, "with");
        if (action.equals("actions/checkout")) {
            require(
                    problems,
                    options.equals(Map.of("fetch-depth", "0", "persist-credentials", "false")),
                    name + "it takes something else than the commit of the run with all tags");
        }
        if (action.equals("actions/download-artifact")) {
            require(
                    problems,
                    options.equals(Map.of(
                            "artifact-ids", "${{ needs.build.outputs.files }}", "path", "${{ runner.temp }}/files")),
                    name + "it does not take the files of this run by their number");
        }
        if (action.equals("actions/upload-artifact")) {
            boolean checked = id.equals("check");
            require(
                    problems,
                    value(step, "id").equals("keep")
                            && options.equals(Map.of(
                                    "name",
                                    (checked ? "github-pages" : "built-site") + "-${{ github.run_attempt }}",
                                    "path",
                                    checked ? "${{ runner.temp }}/artifact.tar" : "target/website/files",
                                    "if-no-files-found",
                                    "error",
                                    "retention-days",
                                    "7")),
                    name + "another attempt could replace the files, or a failed job cannot be repeated");
        }
    }

    private static void require(List<String> problems, boolean condition, String problem) {
        if (!condition) {
            problems.add(problem);
        }
    }

    /** FC-01, FC-14, FC-16 and FC-41. */
    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            '  push:\n'                    | '  workflow_dispatch:\n  push:\n'     | on
            '  push:\n'                    | '  pull_request:\n  push:\n'          | on
            '  push:\n'                    | '  schedule:\n    - cron: "1 1 * * 1"\n  push:\n' | on
            'push:\n    branches: [main]'  | 'push:\n    branches: [main, dev]'    | on
            'push:\n    branches: [main]'  | 'push:\n    branches: [main]\n    paths: [docs]' | on
            'push:\n    branches: [main]'  | 'push:\n    branches: [main]\n    paths-ignore: [src]' | on
            workflows: [Release]           | workflows: [Release, CI]              | on
            types: [completed]             | types: [requested]                    | on
            'completed]\n    branches: [main]' | 'completed]\n    branches: ["**"]' | on
            'completed]\n    branches: [main]' | 'completed]'                      | on
            group: website                 | 'group: ${{ github.ref }}'            | concurrency
            cancel-in-progress: false      | cancel-in-progress: true              | concurrency
            '  queue: max\n'               | ''                                    | concurrency
            'permissions: {}'              | 'permissions:\n  id-token: write # a' | permissions
            'permissions: {}'              | 'permissions:\n  pages: write # a'    | permissions
            'permissions: {}'              | 'permissions: {}\nenv:\n  BASH_ENV: a' | env
            '    shell: bash'              | '    shell: bash\n    working-directory: a' | defaults
            """)
    void refusesAChangeAboveTheJobs(String right, String wrong, String entry) {
        assertEquals(
                List.of("above the jobs: the entry " + entry + " is not the fixed one"),
                problems(harm(text, right, wrong)));
    }

    /** FC-13 and FC-41. */
    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            '    steps:\n'                 | '    steps:\n      - run: echo\n'                | steps
            '    steps:\n'                 | '    steps:\n      - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1\n' | steps
            actions/deploy-pages@          | example/deploy-pages@                            | steps
            '          artifact_name: ${{ needs.check.outputs.name }}\n' | ''                | steps
            '          artifact_name:'     | '          preview: true\n          artifact_name:' | steps
            steps.compare.outputs.stored != '' | always()                                    | steps
            '[ "$newest" = "$COMMIT" ]'    | true                                             | steps
            '    steps:\n'                 | '    env:\n      A: b\n    steps:\n'             | env
            '    steps:\n'                 | '    defaults:\n      run:\n        shell: sh\n    steps:\n' | defaults
            '    steps:\n'                 | '    container: example.org/a\n    steps:\n'     | container
            '    steps:\n'                 | '    services:\n      a:\n        image: example.org/a\n    steps:\n' | services
            '    steps:\n'                 | '    continue-on-error: true\n    steps:\n'      | continue-on-error
            '    steps:\n'                 | '    if: ${{ always() }}\n    steps:\n'          | if
            'permissions:\n'               | 'permissions:\n      packages: write # a\n'      | permissions
            '      contents: read'         | '      contents: write'                          | permissions
            environment: github-pages      | environment: other                               | environment
            '    environment: github-pages\n' | ''                                            | environment
            needs: [state, check]          | needs: [state, build]                            | needs
            runs-on: ubuntu-latest         | runs-on: self-hosted                             | runs-on
            """)
    void refusesAChangeOfTheJobThatPublishes(String right, String wrong, String entry) {
        int start = text.indexOf("\n  publish:\n");
        String harmed = text.substring(0, start) + harm(text.substring(start), right, wrong);

        assertEquals(List.of("job publish: the entry " + entry + " is not the fixed one"), problems(harmed));
    }

    /** FC-02, FC-14, FC-39 and FR-021. Each change is made in the job that the last column names. */
    @ParameterizedTest(name = "{2}: {0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            'permissions:\n'               | 'permissions:\n      id-token: write # a\n' | state | it has other rights
            'permissions:\n'               | 'permissions:\n      id-token: write # a\n' | build | it has other rights
            'permissions:\n'               | 'permissions:\n      id-token: write # a\n' | check | it has other rights
            pages: read                    | pages: write                     | state | it has other rights
            'permissions:\n'               | 'permissions:\n      pages: write # a\n' | build | it has other rights
            'permissions:\n'               | 'permissions:\n      pages: write # a\n' | check | it has other rights
            conclusion == 'success'        | conclusion != 'failure'          | state | it has another condition
            event == 'workflow_dispatch'   | event != 'push'                  | state | it has another condition
            head_repository.full_name ==   | head_repository.full_name !=     | state | it has another condition
            release.yml                    | other.yml                        | state | it has another condition
            needs.state.outputs.state != '' | always()                        | build | it has another condition
            '    steps:\n'                 | '    if: ${{ always() }}\n    steps:\n' | check | it has another condition
            needs: [state, build]          | needs: state                     | check | it waits for other jobs
            website.py state --wait "$WAIT" | website.py state                | state | it runs other commands
            website.py state --wait "$WAIT" | 'website.py state --wait "$WAIT" || true' | state | it runs other commands
            'build --state'                | 'build --release 1.0.0 --state'  | build | it runs other commands
            website.py check               | website.py build                 | check | it runs other commands
            '    steps:\n'                 | '    env:\n      A: b\n    steps:\n' | build | it has an entry that is not known here
            '    steps:\n'                 | '    container: example.org/a\n    steps:\n' | check | it has an entry that is not known here
            '    steps:\n'                 | '    environment: github-pages\n    steps:\n' | build | it has an entry that is not known here
            '    steps:\n'                 | '    continue-on-error: true\n    steps:\n' | check | it has an entry that is not known here
            '        run: |'               | '        continue-on-error: true\n        run: |' | check | a failure does not stop it, or a step can be left out
            '        run: |'               | '        if: ${{ always() }}\n        run: |' | check | a failure does not stop it, or a step can be left out
            runs-on: ubuntu-latest         | runs-on: self-hosted             | build | it runs on another machine
            actions/download-artifact@     | actions/cache@                   | check | it uses other actions
            github.token                   | secrets.TOKEN                    | state | it has another token
            '          STATE: '            | '          TOKEN: ${{ github.token }}\n          STATE: ' | build | it has another token
            '          STATE: '            | '          A: ${{ toJSON(github) }}\n          STATE: ' | build | it has another token
            steps.keep.outputs.artifact-digest | needs.build.outputs.files    | check | it hands over something else
            """)
    void refusesAnotherJobThatCanDoMoreOrChecksLess(String right, String wrong, String job, String problem) {
        List<String> problems = problems(harmJob(job, right, wrong));

        assertTrue(problems.contains("job " + job + ": " + problem), problems.toString());
    }

    /** R11: which files a job takes and hands over. */
    @ParameterizedTest(name = "{2}: {0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            '-${{ github.run_attempt }}\n          path' | '\n          path' | build | another attempt could replace the files, or a failed job cannot be repeated
            '-${{ github.run_attempt }}\n          path' | '\n          path' | check | another attempt could replace the files, or a failed job cannot be repeated
            'retention-days: 7'            | 'retention-days: 1'              | check | another attempt could replace the files, or a failed job cannot be repeated
            'if-no-files-found: error'     | 'if-no-files-found: ignore'      | build | another attempt could replace the files, or a failed job cannot be repeated
            'artifact-ids: ${{ needs.build.outputs.files }}' | 'name: built-site-1' | check | it does not take the files of this run by their number
            'persist-credentials: false'   | 'persist-credentials: false\n          ref: dev' | build | it takes something else than the commit of the run with all tags
            """)
    void refusesAnotherWayForTheFiles(String right, String wrong, String job, String problem) {
        List<String> problems = problems(harmJob(job, right, wrong));

        assertEquals(1, problems.size(), problems.toString());
        assertTrue(problems.get(0).matches("job " + job + ": .*: " + problem), problems.toString());
    }

    @Test
    void refusesAnotherJob() {
        String harmed = text + "  other:\n    name: Other\n    timeout-minutes: 1\n    permissions: {}\n";

        assertEquals(List.of("the jobs are not the four of the contract"), problems(harmed));
    }

    private static String harmJob(String job, String right, String wrong) {
        int start = text.indexOf("\n  " + job + ":\n");
        assertTrue(start > 0, job);
        Matcher next = Pattern.compile("\n\n  \\w+:\n").matcher(text);
        assertTrue(next.find(start), job);
        return text.substring(0, start)
                + harm(text.substring(start, next.start()), right, wrong)
                + text.substring(next.start());
    }
}
