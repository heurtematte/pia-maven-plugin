package org.eclipse.csi.pia.project;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 002, FR-021: runs the last step of the job {@code snapshot} in {@code ci.yml}, with small programs in place of Git and
 * Maven.
 */
class SnapshotJobTest {
    private static final String COMMIT = "1".repeat(40);
    private static final String TOKEN = "invented-token";

    @TempDir
    private Path root;

    private String output;

    @BeforeEach
    void prepare() throws IOException {
        for (String folder :
                List.of("bin", "temp/snapshot/snapshot-1/target", "temp/snapshot/snapshot-2/target", "work")) {
            Files.createDirectories(root.resolve(folder));
        }
        newestCommit(COMMIT);
        program(
                "mvn",
                "pwd > \"$ROOT/folder\"\nls -A > \"$ROOT/content\"\nprintf '%s\\n' \"$@\" > \"$ROOT/arguments\"");
    }

    @Test
    void storesTheFilesOfTheNewestCommit() throws Exception {
        files("1.1.0-SNAPSHOT");

        assertEquals(0, run());
        String folder = root.resolve("temp/snapshot/snapshot-1").toString();
        assertEquals(
                List.of(
                        "--batch-mode",
                        "--settings",
                        root.resolve("temp/settings.xml").toString(),
                        "org.apache.maven.plugins:maven-deploy-plugin:3.2.0:deploy-file",
                        "-DrepositoryId=github",
                        "-Durl=https://maven.pkg.github.com/example/plugin",
                        "-DpomFile=" + folder + "/pom.xml",
                        "-Dfile=" + folder + "/target/pia-maven-plugin-1.1.0-SNAPSHOT.jar",
                        "-Dsources=" + folder + "/target/pia-maven-plugin-1.1.0-SNAPSHOT-sources.jar",
                        "-Djavadoc=" + folder + "/target/pia-maven-plugin-1.1.0-SNAPSHOT-javadoc.jar"),
                Files.readAllLines(root.resolve("arguments")));
    }

    /** In a folder with a POM, Maven would read it and load its plugins next to the token. */
    @Test
    void callsMavenInAnEmptyFolder() throws Exception {
        files("1.1.0-SNAPSHOT");

        assertEquals(0, run());
        assertEquals("", Files.readString(root.resolve("content")));
    }

    @Test
    void writesTheTokenNowhere() throws Exception {
        files("1.1.0-SNAPSHOT");

        assertEquals(0, run());
        assertFalse(output.contains(TOKEN));
        assertFalse(Files.readString(root.resolve("arguments")).contains(TOKEN));
        String settings = Files.readString(root.resolve("temp/settings.xml"));
        assertFalse(settings.contains(TOKEN));
        assertTrue(settings.contains("<password>${env.GITHUB_TOKEN}</password>"));
    }

    /** Unsigned files must not take the number of a release. */
    @Test
    void leavesOutTheVersionOfARelease() throws Exception {
        files("1.1.0");

        assertEquals(0, run());
        assertTrue(output.contains("1.1.0 is no SNAPSHOT version"), output);
        assertNothingIsStored();
    }

    /** A slow or repeated run of an older commit must not replace the files of a newer one. */
    @Test
    void leavesOutACommitThatIsNotTheNewestOne() throws Exception {
        files("1.1.0-SNAPSHOT");
        newestCommit("2".repeat(40));

        assertEquals(0, run());
        assertTrue(output.contains("newer commit"), output);
        assertNothingIsStored();
    }

    @Test
    void failsIfGitHubDoesNotNameTheNewestCommit() throws Exception {
        files("1.1.0-SNAPSHOT");
        program("git", "exit 128");
        assertTrue(run() != 0);
        assertNothingIsStored();

        program("git", "exit 0");
        assertTrue(run() != 0);
        assertNothingIsStored();
    }

    @Test
    void failsIfAFileIsMissing() throws Exception {
        assertTrue(run() != 0);

        for (String part : List.of("snapshot-1", "snapshot-2")) {
            files("1.1.0-SNAPSHOT");
            Files.delete(part(part).resolve("target/pia-maven-plugin-1.1.0-SNAPSHOT-sources.jar"));
            assertTrue(run() != 0);
            assertNothingIsStored();
        }
        for (String part : List.of("snapshot-1", "snapshot-2")) {
            files("1.1.0-SNAPSHOT");
            Files.delete(part(part).resolve("target/pia-maven-plugin-1.1.0-SNAPSHOT-sources.jar"));
        }
        assertTrue(run() != 0);
        assertNothingIsStored();
    }

    /** Each part has tested only the files that it has built itself. */
    @Test
    void failsIfThePartsHaveBuiltDifferentFiles() throws Exception {
        for (String file : List.of("pom.xml", "target/pia-maven-plugin-1.1.0-SNAPSHOT.jar", "target/another.jar")) {
            files("1.1.0-SNAPSHOT");
            Files.writeString(part("snapshot-2").resolve(file), "other");

            assertTrue(run() != 0);
            assertTrue(output.contains(file.replaceFirst(".*/", "")), output);
            assertNothingIsStored();
        }
    }

    /** An upload that fails or gets no answer. Somebody can repeat the job. */
    @Test
    void failsIfMavenFails() throws Exception {
        files("1.1.0-SNAPSHOT");
        program("mvn", "exit 1");

        assertTrue(run() != 0);
        program("mvn", "exit 0");
        assertEquals(0, run());
    }

    private void assertNothingIsStored() {
        assertFalse(Files.exists(root.resolve("arguments")));
    }

    private void files(String version) throws IOException {
        for (String part : List.of("snapshot-1", "snapshot-2")) {
            Files.writeString(part(part).resolve("pom.xml"), "<project/>");
            for (String ending : List.of("", "-sources", "-javadoc")) {
                Files.writeString(part(part).resolve("target/pia-maven-plugin-" + version + ending + ".jar"), ending);
            }
        }
    }

    private Path part(String name) {
        return root.resolve("temp/snapshot").resolve(name);
    }

    private void newestCommit(String commit) throws IOException {
        program("git", "printf '%s\\trefs/heads/main\\n' " + commit);
    }

    private void program(String name, String commands) throws IOException {
        Path file = root.resolve("bin").resolve(name);
        Files.writeString(file, "#!/bin/sh\n" + commands + "\n");
        assertTrue(file.toFile().setExecutable(true));
    }

    /** Runs the commands as GitHub does with {@code shell: bash}. */
    private int run() throws Exception {
        Map<String, Object> workflow = Yaml.parse(Files.readString(Path.of(".github/workflows/ci.yml")));
        List<?> steps = Yaml.list(Yaml.map(Yaml.map(workflow, "jobs"), "snapshot"), "steps");
        Path script = root.resolve("step.sh");
        Files.writeString(script, Yaml.value(steps.get(steps.size() - 1), "run").toString());
        Path log = root.resolve("output");
        ProcessBuilder builder =
                new ProcessBuilder("bash", "--noprofile", "--norc", "-eo", "pipefail", script.toString());
        builder.directory(root.resolve("work").toFile())
                .redirectErrorStream(true)
                .redirectOutput(log.toFile());
        builder.environment().clear();
        builder.environment()
                .putAll(Map.of(
                        "PATH",
                        root.resolve("bin") + ":" + System.getenv("PATH"),
                        "ROOT",
                        root.toString(),
                        "RUNNER_TEMP",
                        root.resolve("temp").toString(),
                        "GITHUB_SERVER_URL",
                        "https://github.com",
                        "GITHUB_REPOSITORY",
                        "example/plugin",
                        "GITHUB_SHA",
                        COMMIT,
                        "GITHUB_ACTOR",
                        "somebody",
                        "GITHUB_TOKEN",
                        TOKEN));
        Process process = builder.start();
        assertTrue(process.waitFor(30, TimeUnit.SECONDS));
        output = Files.readString(log);
        return process.exitValue();
    }
}
