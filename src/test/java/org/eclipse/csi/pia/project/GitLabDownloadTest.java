package org.eclipse.csi.pia.project;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.eclipse.csi.pia.mock.MockGitLab;
import org.eclipse.csi.pia.mock.MockGitLab.Job;
import org.eclipse.csi.pia.project.Examples.Platform;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The commands of the example for GitLab CI that fetch the files of the build job, with a small server that plays
 * GitLab: publication-job.md, "How the examples are tested", SEC-004b.
 */
@EnabledOnOs(OS.LINUX)
class GitLabDownloadTest {
    private static final byte[] FILES = MockGitLab.archive(Map.of("target/bom.json", "right"), Set.of());
    private static final byte[] OTHER_FILES = MockGitLab.archive(Map.of("target/bom.json", "wrong"), Set.of());

    @TempDir
    private Path folder;

    private MockGitLab gitLab;

    @BeforeEach
    void start() throws IOException {
        gitLab = new MockGitLab("invented-job-token");
        Files.createDirectories(folder.resolve("reviewed"));
        Files.writeString(folder.resolve("reviewed/pom.xml"), "reviewed");
    }

    @AfterEach
    void stop() {
        gitLab.close();
    }

    private static Job build() {
        return MockGitLab.job(10, "build").withArchive(FILES);
    }

    static Stream<List<Job>> pipelinesWithOneBuildJob() {
        Job other = MockGitLab.job(11, "test").withArchive(OTHER_FILES);
        return Stream.of(
                List.of(build()),
                List.of(other.withStageAndUser("build"), build().withStageAndUser("build")),
                List.of(
                        MockGitLab.job(11, "build-docs"),
                        MockGitLab.job(12, "Build"),
                        MockGitLab.job(9, "prebuild"),
                        build()),
                List.of(MockGitLab.job(12, "build").withStatus("failed").withArchive(OTHER_FILES), build()),
                Stream.concat(
                                Stream.of(build()),
                                Stream.iterate(11, id -> id + 1).limit(30).map(id -> MockGitLab.job(id, "test-" + id)))
                        .toList());
    }

    @ParameterizedTest
    @MethodSource("pipelinesWithOneBuildJob")
    void takesTheFilesOfTheBuildJob(List<Job> jobs) throws Exception {
        for (String shell : List.of("sh", "bash")) {
            JobRun job = job(shell, jobs);

            assertEquals(0, run(job), job::output);
            assertEquals("right", Files.readString(job.checkout().resolve("target/bom.json")));
            assertTrue(callsMaven(shell));
        }
        assertEquals("/api/v4/jobs/10/artifacts", gitLab.requests().get(1));
    }

    static Stream<List<Job>> pipelinesThatDoNotFit() {
        return Stream.of(
                List.of(),
                List.of(MockGitLab.job(11, "test").withStageAndUser("build").withArchive(FILES)),
                List.of(build().withStatus("failed")),
                List.of(build(), MockGitLab.job(12, "build").withArchive(FILES)),
                List.of(MockGitLab.job(10, "build")),
                List.of(build().thatIsCut()),
                List.of(build().thatIsElsewhere()),
                List.of(build().withArchive(
                                "<html>Please log in</html>".getBytes(java.nio.charset.StandardCharsets.UTF_8))));
    }

    @ParameterizedTest
    @MethodSource("pipelinesThatDoNotFit")
    void stopsBeforeItCallsMaven(List<Job> jobs) throws Exception {
        for (String shell : List.of("sh", "bash")) {
            JobRun job = job(shell, jobs);

            assertNotEquals(0, run(job), job::output);
            assertFalse(callsMaven(shell), job::output);
        }
        assertFalse(gitLab.requests().contains("/elsewhere"));
    }

    static Stream<List<Job>> pipelinesWithoutExactlyOneBuildJob() {
        return pipelinesThatDoNotFit().limit(4);
    }

    @ParameterizedTest
    @MethodSource("pipelinesWithoutExactlyOneBuildJob")
    void saysThatThereIsNotOneBuildJob(List<Job> jobs) throws Exception {
        JobRun job = job("sh", jobs);

        assertNotEquals(0, run(job));
        assertTrue(job.output().contains("There is not exactly one successful job \"build\""), job::output);
        assertEquals(1, gitLab.requests().size());
    }

    /** Neither a name nor a link of the archive leads to a file outside of the new folder. */
    @ParameterizedTest
    @ValueSource(strings = {"sh", "bash"})
    void nothingLeavesTheNewFolder(String shell) throws Exception {
        Path outside = Files.createDirectories(folder.resolve("outside"));
        Map<String, String> files = new LinkedHashMap<>();
        files.put("target/bom.json", "right");
        files.put("../escaped", "foreign");
        files.put("../../target/bom.json", "foreign");
        files.put(outside.resolve("absolute/target/bom.json").toString(), "foreign");
        files.put("link", outside.toString());
        files.put("link/target/bom.json", "foreign");
        JobRun job = job(shell, List.of(build().withArchive(MockGitLab.archive(files, Set.of("link")))));
        Set<String> before = files(folder);

        int exit = run(job);

        // It depends on the program that unpacks whether the job stops at such a name.
        assertEquals(exit == 0, callsMaven(shell));
        Set<String> after = files(folder);
        after.removeAll(before);
        after.removeIf(file -> file.startsWith(shell + "/tmp/")
                || file.matches(shell + "/(step\\w+\\.sh|output|bin/.*)")
                || file.equals("maven-" + shell)
                || file.matches(shell + "/builds/my-product/(.*/)?target/bom\\.json")
                || file.equals(shell + "/builds/my-product/pom.xml"));
        assertEquals(Set.of(), after);
        assertFalse(Files.exists(outside.resolve("target")));
    }

    /** Without the check of the number, the job would go on. This shows that the tests above can fail. */
    @ParameterizedTest
    @ValueSource(strings = {"&per_page=100", " --fail ", "\"name\":\"build\","})
    void eachPartOfTheCommandsIsNecessary(String part) throws Exception {
        String wrong = Platform.GITLAB_CI.example().replace(part, part.equals(" --fail ") ? " " : "");
        List<Job> jobs = part.startsWith("&")
                ? pipelinesWithOneBuildJob().reduce((first, second) -> second).orElseThrow()
                : List.of(build(), MockGitLab.job(12, "test").withArchive(OTHER_FILES));
        JobRun job = job("sh", part.equals(" --fail ") ? List.of(MockGitLab.job(10, "build")) : jobs);

        int exit = job.run(Examples.steps(Platform.GITLAB_CI, wrong));

        assertNotEquals(0, exit);
        // The server has answered 404. Only the program that unpacks notices that this is no archive.
        assertEquals(
                part.equals(" --fail "),
                !job.output().contains("curl") && !job.output().contains("exactly one"));
    }

    private JobRun job(String shell, List<Job> jobs) throws IOException {
        jobs.forEach(gitLab::job);
        return new JobRun(Platform.GITLAB_CI, folder.resolve(shell))
                .repository(folder.resolve("reviewed"))
                .gitLab(gitLab)
                .shell(shell)
                .program("mvn", "touch '" + folder.resolve("maven-" + shell) + "'");
    }

    private static int run(JobRun job) throws Exception {
        return job.run(Examples.steps(Platform.GITLAB_CI, Platform.GITLAB_CI.example()));
    }

    private boolean callsMaven(String shell) {
        return Files.exists(folder.resolve("maven-" + shell));
    }

    private static Set<String> files(Path folder) throws IOException {
        Set<String> names = new TreeSet<>();
        try (Stream<Path> all = Files.walk(folder)) {
            all.filter(file -> !Files.isDirectory(file))
                    .forEach(file -> names.add(folder.relativize(file).toString()));
        }
        return names;
    }
}
