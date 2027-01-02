package org.eclipse.csi.pia.project;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 004, FR-022 and FR-035: runs the first and the third step of the job {@code publish} in {@code website.yml}, with small
 * programs in place of {@code gh} and {@code curl}. Each of them answers with the content of a file, and fails if there is
 * none.
 */
class WebsitePublicationTest {
    private static final String COMMIT = "1".repeat(40);
    private static final String NEWER = "2".repeat(40);
    private static final String TAGGED = "3".repeat(40);
    private static final String CHECKSUM = "4".repeat(64);
    private static final String STORED = "1 55 sha256:" + CHECKSUM;
    private static final String TOKEN = "invented-token";

    @TempDir
    private Path root;

    private final Map<String, String> state = new HashMap<>();
    private String output;

    @BeforeEach
    void prepare() throws Exception {
        Files.createDirectories(root.resolve("bin"));
        program("gh", """
                case "$2" in
                  repos/example/plugin/git/ref/heads/main) file=newest ;;
                  repos/example/plugin/commits/tags/v1.0.0) file=tag ;;
                  "repos/example/plugin/actions/runs/7/artifacts?name=github-pages-1") file=archive ;;
                  *) echo "unexpected: $2"; exit 1 ;;
                esac
                cat "$ROOT/$file"
                """);
        program("curl", """
                for last; do
                  if [ "$previous" = --output ]; then cat "$ROOT/list" > "$last" || exit 6; fi
                  previous=$last
                done
                [ "$last" = https://repo1.maven.org/maven2/org/eclipse/csi/pia-maven-plugin/maven-metadata.xml ] || exit 3
                cat "$ROOT/status"
                """);
        state.putAll(
                Map.of("COMMIT", COMMIT, "RELEASE", "1.0.0", "RELEASE_COMMIT", TAGGED, "VERSIONS", checksum("1.0.0")));
        answer("newest", COMMIT);
        answer("tag", TAGGED);
        answer("archive", STORED);
        versions("1.0.0");
    }

    @Test
    void goesOnIfNothingHasChanged() throws Exception {
        assertEquals(0, compare());
        assertPublishes(true);
        assertEquals(0, compareAgain());
    }

    @Test
    void goesOnBeforeTheFirstRelease() throws Exception {
        state.putAll(Map.of("RELEASE", "", "RELEASE_COMMIT", "", "VERSIONS", checksum()));
        answer("status", "404");
        Files.delete(root.resolve("tag"));

        assertEquals(0, compare());
        assertPublishes(true);
    }

    /** The checksum is the one of {@code state.py}: sorted, each version once, without those of a test. */
    @Test
    void readsTheListOfVersionsAsTheJobStateDoes() throws Exception {
        state.put("VERSIONS", checksum("1.0.0", "1.10.0", "1.9.0"));
        versions("1.9.0", "1.10.0", "2.0.0-beta.1", "1.0.0", "1.9.0", "3.0.0-SNAPSHOT", "01.2.3", "1.2");

        assertEquals(0, compare());
        assertPublishes(true);

        state.put("VERSIONS", checksum());
        versions("1.0.0-beta.1");
        assertEquals(0, compare());
        assertPublishes(true);
    }

    /** FC-11. */
    @ParameterizedTest
    @ValueSource(
            strings = {
                "1 55 sha256:5555555555555555555555555555555555555555555555555555555555555555",
                "2 55 56 sha256:" + "4444444444444444444444444444444444444444444444444444444444444444"
                        + " sha256:4444444444444444444444444444444444444444444444444444444444444444",
                "0",
                "1 55",
                "1 55 ",
                ""
            })
    void failsWithoutExactlyTheCheckedArchive(String answer) throws Exception {
        answer("archive", answer);

        assertNotEquals(0, compare());
        assertPublishes(false);
        assertTrue(output.contains("::error title=Nothing was published::"), output);
    }

    /** FC-15. */
    @Test
    void publishesNothingAfterANewerRelease() throws Exception {
        versions("1.0.0", "1.1.0");

        assertEquals(0, compare());
        assertPublishes(false);
        assertTrue(output.contains("::notice title=Nothing was published::Maven Central has other versions"), output);
    }

    /** FC-17. */
    @Test
    void publishesNothingAfterANewerCommit() throws Exception {
        answer("newest", NEWER);

        assertEquals(0, compare());
        assertPublishes(false);
        assertTrue(output.contains("::notice title=Nothing was published::"), output);
        assertTrue(output.contains(NEWER), output);
    }

    /** FC-18: a merge and a release start two runs. Only the one with the newest commit and list publishes. */
    @Test
    void onlyTheNewestOfTwoRunsPublishes() throws Exception {
        answer("newest", NEWER);
        answer("tag", TAGGED);
        versions("1.0.0", "1.1.0");
        for (List<String> order : List.of(List.of("merge", "release"), List.of("release", "merge"))) {
            for (String run : order) {
                // The run of the merge began before the release, the other one after both.
                state.put("COMMIT", NEWER);
                state.put("VERSIONS", run.equals("merge") ? checksum("1.0.0") : checksum("1.0.0", "1.1.0"));
                assertEquals(0, compare());
                assertPublishes(run.equals("release"));
            }
        }
        state.put("COMMIT", COMMIT);
        assertEquals(0, compare());
        assertPublishes(false);
    }

    @ParameterizedTest
    @ValueSource(strings = {"newest", "tag", "archive", "list", "status"})
    void failsWithoutAnAnswer(String file) throws Exception {
        Files.delete(root.resolve(file));
        assertNotEquals(0, compare());
        assertPublishes(false);

        answer(file, "");
        assertNotEquals(0, compare());
        assertPublishes(false);
    }

    @ParameterizedTest
    @ValueSource(strings = {"500", "403", "429", "302", "000"})
    void failsAfterAnErrorOfMavenCentral(String status) throws Exception {
        answer("status", status);

        assertNotEquals(0, compare());
        assertPublishes(false);
        assertTrue(output.contains(status), output);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "<metadata><versioning><versions><version>1.0.0</version>",
                "<metadata></metadata>",
                "<html>1.0.0</html>"
            })
    void failsWithAPartOfTheList(String list) throws Exception {
        answer("list", list);

        assertNotEquals(0, compare());
        assertPublishes(false);
    }

    @Test
    void failsIfTheTagHasMoved() throws Exception {
        answer("tag", NEWER);

        assertNotEquals(0, compare());
        assertPublishes(false);
        assertTrue(output.contains("v1.0.0 no longer leads to " + TAGGED), output);
    }

    @ParameterizedTest
    @ValueSource(strings = {"COMMIT", "VERSIONS", "CHECKSUM"})
    void failsWithoutAState(String name) throws Exception {
        state.put(name, "");

        assertNotEquals(0, compare());
        assertPublishes(false);
    }

    /** FC-33: the action has published the archive that had this name at that moment. */
    @ParameterizedTest
    @ValueSource(
            strings = {
                "1 55 sha256:5555555555555555555555555555555555555555555555555555555555555555",
                "1 56 sha256:4444444444444444444444444444444444444444444444444444444444444444",
                "0"
            })
    void saysToTurnTheSiteOffIfTheArchiveWasReplaced(String answer) throws Exception {
        answer("archive", answer);

        assertNotEquals(0, compareAgain());
        assertTrue(output.contains("::error title=Turn GitHub Pages off now::"), output);
        assertTrue(output.contains("docs/maintaining.md"), output);
    }

    @Test
    void failsIfNobodySaysWhatWasPublished() throws Exception {
        Files.delete(root.resolve("archive"));

        assertNotEquals(0, compareAgain());
        assertTrue(output.contains("::error title=Result unknown::"), output);
    }

    @Test
    void writesTheTokenNowhere() throws Exception {
        compare();
        assertFalse(output.contains(TOKEN));
        compareAgain();
        assertFalse(output.contains(TOKEN));
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                assertFalse(Files.readString(file).contains(TOKEN), file.toString());
            }
        }
    }

    private void versions(String... versions) throws IOException {
        answer("status", "200");
        answer(
                "list",
                Stream.of(versions)
                        .map(version -> "      <version>" + version + "</version>\n")
                        .collect(Collectors.joining(
                                "",
                                "<metadata>\n  <versioning>\n    <latest>9.9.9</latest>\n    <versions>\n",
                                "    </versions>\n  </versioning>\n</metadata>\n")));
    }

    private static String checksum(String... sorted) throws Exception {
        String lines = Stream.of(sorted).map(version -> version + "\n").collect(Collectors.joining());
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(lines.getBytes(StandardCharsets.US_ASCII));
        return HexFormat.of().formatHex(digest);
    }

    private void answer(String file, String text) throws IOException {
        Files.writeString(root.resolve(file), text);
    }

    private void program(String name, String commands) throws IOException {
        Path file = root.resolve("bin").resolve(name);
        Files.writeString(file, "#!/bin/sh\n" + commands);
        assertTrue(file.toFile().setExecutable(true));
    }

    /** Whether the second step would run. */
    private void assertPublishes(boolean expected) throws IOException {
        assertEquals(expected ? "stored=" + STORED + "\n" : "", Files.readString(root.resolve("outputs")), output);
    }

    private int compare() throws Exception {
        Map<String, String> variables = new HashMap<>(Map.of("CHECKSUM", CHECKSUM));
        variables.putAll(state);
        return run(0, variables);
    }

    private int compareAgain() throws Exception {
        return run(2, Map.of("STORED", STORED));
    }

    /** Runs the commands as GitHub does with {@code shell: bash}. */
    private int run(int step, Map<String, String> variables) throws Exception {
        Map<String, Object> workflow = Yaml.parse(Files.readString(Path.of(".github/workflows/website.yml")));
        List<?> steps = Yaml.list(Yaml.map(Yaml.map(workflow, "jobs"), "publish"), "steps");
        Path temp = Files.createDirectories(root.resolve("temp"));
        Files.writeString(root.resolve("outputs"), "");
        Path script = root.resolve("step.sh");
        Files.writeString(script, Yaml.value(steps.get(step), "run").toString());
        Path log = root.resolve("log");
        ProcessBuilder builder =
                new ProcessBuilder("bash", "--noprofile", "--norc", "-eo", "pipefail", script.toString());
        builder.directory(temp.toFile()).redirectErrorStream(true).redirectOutput(log.toFile());
        builder.environment().clear();
        builder.environment().putAll(variables);
        builder.environment()
                .putAll(Map.of(
                        "PATH",
                        root.resolve("bin") + ":" + System.getenv("PATH"),
                        "ROOT",
                        root.toString(),
                        "RUNNER_TEMP",
                        temp.toString(),
                        "GITHUB_OUTPUT",
                        root.resolve("outputs").toString(),
                        "GITHUB_REPOSITORY",
                        "example/plugin",
                        "GITHUB_RUN_ID",
                        "7",
                        "NAME",
                        "github-pages-1",
                        "GH_TOKEN",
                        TOKEN));
        Process process = builder.start();
        assertTrue(process.waitFor(30, TimeUnit.SECONDS));
        output = Files.readString(log);
        return process.exitValue();
    }
}
