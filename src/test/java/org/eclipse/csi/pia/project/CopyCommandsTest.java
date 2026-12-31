package org.eclipse.csi.pia.project;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.eclipse.csi.pia.project.Examples.Platform;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The commands of each example take only the SBOMs out of the files of the build job: publication-job.md, rules J3 and
 * J11. A small program stands in for Maven. The commands need the tools of GNU or BusyBox.
 */
@EnabledOnOs(OS.LINUX)
class CopyCommandsTest {
    private static final Map<String, String> REVIEWED = Map.of(
            "pom.xml", "reviewed",
            ".mvn/publish-settings.xml", "reviewed",
            "publish/pom.xml", "reviewed",
            "publish/.mvn/publish-settings.xml", "reviewed");

    private static final Map<String, String> SBOMS = Map.of(
            "target/bom.json", "root",
            "core/target/bom.json", "core",
            "a folder\nwith a line break/target/bom.json", "line break",
            "$(touch started)/target/bom.json", "command",
            "-t/target/bom.json", "option");

    private static final List<String> FOREIGN = List.of(
            "pom.xml",
            "publish/pom.xml",
            ".mvn/publish-settings.xml",
            "publish/.mvn/publish-settings.xml",
            ".mvn/maven.config",
            ".mvn/jvm.config",
            ".mvn/extensions.xml",
            "publish/.mvn/extensions.xml",
            ".git/config",
            "mvnw",
            "bom.json",
            "core/bom.json",
            "core/target/classes/bom.json",
            "core/target/bom.xml",
            "core/target/bom.json.sh",
            "nottarget/bom.json");

    @TempDir
    private Path folder;

    private Path files;

    @BeforeEach
    void writeTheFolders() throws IOException {
        files = folder.resolve("files");
        write(folder.resolve("reviewed"), REVIEWED);
        write(files, SBOMS);
        for (String file : FOREIGN) {
            write(files, Map.of(file, "foreign"));
        }
        // A folder with the name of the SBOM, a link to a file and a link to a folder.
        write(files, Map.of("a/target/bom.json/x", "foreign"));
        write(folder, Map.of("outside/target/bom.json", "foreign"));
        Files.createDirectories(files.resolve("b/target"));
        Files.createSymbolicLink(files.resolve("b/target/bom.json"), folder.resolve("outside/target/bom.json"));
        Files.createSymbolicLink(files.resolve("c"), folder.resolve("outside"));
    }

    static Stream<Arguments> jobs() {
        return Stream.of(Platform.values())
                .flatMap(platform -> Stream.of("sh", "bash")
                        .flatMap(shell ->
                                Stream.of(false, true).map(dedicated -> Arguments.of(platform, shell, dedicated))));
    }

    /** 001-FC-03. */
    @ParameterizedTest(name = "{0} with {1}, dedicated POM: {2}")
    @MethodSource("jobs")
    void takesOnlyTheSboms(Platform platform, String shell, boolean dedicated) throws Exception {
        JobRun job = job(platform).shell(shell);

        int exit =
                job.run(Examples.steps(platform, dedicated ? Examples.withDedicatedPom(platform) : platform.example()));

        assertEquals(0, exit, job::output);
        Map<String, String> expected = new TreeMap<>(REVIEWED);
        expected.putAll(SBOMS);
        Map<String, String> found = read(job.checkout());
        // The program that unpacks the archive on GitLab CI makes a small text file out of the link.
        if (platform == Platform.GITLAB_CI) {
            assertEquals(folder.resolve("outside/target/bom.json").toString(), found.remove("b/target/bom.json"));
        }
        assertEquals(expected, found);
        assertEquals(
                List.of(
                        dedicated
                                ? job.checkout().resolve("publish").toString()
                                : job.checkout().toString()),
                callsOfMaven());
    }

    /** A file of the checkout stands where one of the SBOMs needs a folder. */
    @ParameterizedTest
    @EnumSource
    void stopsIfOneOfTheCopiesFails(Platform platform) throws Exception {
        write(files, Map.of("mvnw-folder/target/bom.json", "SBOM"));
        write(folder.resolve("reviewed"), Map.of("mvnw-folder", "a file"));
        JobRun job = job(platform);

        assertNotEquals(0, job.run(Examples.steps(platform, platform.example())));
        assertEquals(List.of(), callsOfMaven());

        String harmed = platform.example().replaceAll("cp --parents -t (\\S+) \\{} \\+", "cp --parents {} $1 \\\\;");
        assertNotEquals(platform.example(), harmed);
        // In the Jenkinsfile, Groovy would change this backslash.
        if (platform != Platform.JENKINS) {
            assertEquals(0, again(platform).run(Examples.steps(platform, harmed)));
            assertEquals(1, callsOfMaven().size());
        }
    }

    /** Without the folder of their own, the foreign files reach the checkout. This shows that the test can fail. */
    @ParameterizedTest
    @EnumSource(names = {"GITHUB_ACTIONS", "JENKINS"})
    void aWrongVersionTakesOverForeignFiles(Platform platform) throws Exception {
        String harmed = platform == Platform.JENKINS
                ? platform.example()
                        .replace("dir('files')", "dir('checkout')")
                        .replace("../checkout", "../checkout || true")
                : platform.example()
                        .replace("path: ${{ runner.temp }}/files", "merge-multiple: true")
                        .replaceAll("cd \"\\$RUNNER_TEMP/files\"\\n.*\\n", "true\n");
        JobRun job = job(platform);

        assertEquals(0, job.run(Examples.steps(platform, harmed)), job::output);
        assertTrue(read(job.checkout()).containsKey(".mvn/extensions.xml"));
        assertEquals("foreign", read(job.checkout()).get("pom.xml"));
    }

    /** FC-44: the job for a staged release copies three SBOMs from the repository, each with a call of its own. */
    @ParameterizedTest
    @ValueSource(strings = {"", "my-product", "my-core", "my-api"})
    void stopsIfOneOfTheReleasedSbomsIsMissing(String missing) throws Exception {
        String text = Examples.example("staged-release.yml");
        String goOn = text.replaceAll("copy_sbom my-.*", "$0 || true");
        assertNotEquals(text, goOn);

        JobRun job = stagedJob("job", missing);
        assertEquals(missing.isEmpty(), job.run(Examples.stagedSteps(text)) == 0, job::output);
        assertEquals(0, stagedJob("second-job", missing).run(Examples.stagedSteps(goOn)));

        if (missing.isEmpty()) {
            Path released = folder.resolve("job/temp/released");
            assertEquals(
                    Map.of(
                            "target/bom.json", "my-product",
                            "core/target/bom.json", "my-core",
                            "api/target/bom.json", "my-api"),
                    read(released));
            assertEquals(released.toString(), callsOfMaven().get(0));
        }
    }

    private JobRun stagedJob(String name, String missing) throws IOException {
        return newJob(Platform.GITHUB_ACTIONS, name).program("mvn", """
                pwd >> '%s'
                for option; do
                  case "$option" in
                    -Dartifact=org.example:*:1.1.0:json:cyclonedx) name=${option#*:}; name=${name%%%%:*} ;;
                    -DoutputDirectory=*) to=${option#*=} ;;
                  esac
                done
                if [ "$name" = '%s' ]; then exit 1; fi
                mkdir -p "$to"
                printf %%s "$name" > "$to/$name-1.1.0-cyclonedx.json"
                """.formatted(folder.resolve("calls"), missing));
    }

    private JobRun job(Platform platform) throws IOException {
        return newJob(platform, "job");
    }

    private JobRun again(Platform platform) throws IOException {
        return newJob(platform, "second-job");
    }

    private JobRun newJob(Platform platform, String name) throws IOException {
        return new JobRun(platform, folder.resolve(name))
                .repository(folder.resolve("reviewed"))
                .files(files)
                .program("mvn", "pwd >> '" + folder.resolve("calls") + "'");
    }

    private List<String> callsOfMaven() throws IOException {
        Path calls = folder.resolve("calls");
        try (Stream<Path> all = Files.walk(folder)) {
            assertFalse(all.anyMatch(file -> file.endsWith("started")), "the name of a folder was run as a command");
        }
        return Files.exists(calls) ? Files.readAllLines(calls) : List.of();
    }

    private static void write(Path folder, Map<String, String> texts) throws IOException {
        for (Map.Entry<String, String> text : texts.entrySet()) {
            Path file = folder.resolve(text.getKey());
            Files.createDirectories(file.getParent());
            Files.writeString(file, text.getValue());
        }
    }

    private static Map<String, String> read(Path folder) throws IOException {
        Map<String, String> texts = new TreeMap<>();
        List<Path> all = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(folder)) {
            walk.filter(file -> !Files.isDirectory(file)).forEach(all::add);
        }
        for (Path file : all) {
            texts.put(folder.relativize(file).toString(), Files.readString(file));
        }
        return texts;
    }
}
