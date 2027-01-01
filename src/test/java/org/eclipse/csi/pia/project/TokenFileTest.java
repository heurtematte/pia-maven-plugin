package org.eclipse.csi.pia.project;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.eclipse.csi.pia.project.Examples.Kind;
import org.eclipse.csi.pia.project.Examples.Platform;
import org.eclipse.csi.pia.project.Examples.Step;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The commands of {@code docs/examples/other-platform.sh} write the token into a file. Nothing of it remains, whatever
 * happens: publication-job.md, "A platform that the plugin does not know", SEC-010a.
 */
@EnabledOnOs(OS.LINUX)
class TokenFileTest {
    private static final String EXAMPLE = Platform.OTHER.example();

    /** A signal to this group of processes reaches the shell and the program that it waits for. */
    private static final String GROUP = "-";

    @TempDir
    private Path folder;

    private JobRun job;

    @BeforeEach
    void prepare() throws IOException {
        for (String file : List.of("files/target/bom.json", "reviewed/pom.xml")) {
            Files.createDirectories(folder.resolve(file).getParent());
            Files.writeString(folder.resolve(file), "text");
        }
        job = new JobRun(Platform.OTHER, folder.resolve("job"))
                .repository(folder.resolve("reviewed"))
                .files(folder.resolve("files"));
    }

    @ParameterizedTest
    @CsvSource({"sh, 0", "sh, 1", "bash, 0", "bash, 1"})
    void nothingRemainsAfterMaven(String shell, int exit) throws Exception {
        // The program finds the token, in a folder that only this user can read.
        job.shell(shell).program("mvn", """
                file=$(echo "$@" | sed 's/.*tokenSource=file:\\([^ ]*\\).*/\\1/')
                test "$(cat "$file")" = invented-token || exit 9
                test "$(stat -c %%a "$(dirname "$file")")" = 700 || exit 8
                touch "$checkout/../maven-was-called"
                exit %d""".formatted(exit));

        assertEquals(exit, job.run(Examples.steps(Platform.OTHER, EXAMPLE)), job::output);
        assertTrue(wasCalled());
        assertEquals(List.of(), remains());
    }

    @ParameterizedTest
    @ValueSource(strings = {"sh", "bash"})
    void mavenIsNotCalledWithoutAToken(String shell) throws Exception {
        job.shell(shell)
                .program("mvn", "touch \"$checkout/../maven-was-called\"")
                .program("get-id-token", "echo no-token\nexit 3");

        assertEquals(3, job.run(Examples.steps(Platform.OTHER, EXAMPLE)));
        assertFalse(wasCalled());
        assertEquals(List.of(), remains());
    }

    @ParameterizedTest
    @CsvSource({"sh, TERM", "sh, INT", "sh, HUP", "bash, TERM", "bash, INT", "bash, HUP"})
    void nothingRemainsAfterASignalWhileMavenRuns(String shell, String signal) throws Exception {
        job.shell(shell).program("mvn", "touch \"$checkout/../maven-was-called\"\nsleep 60");
        Process process = start(EXAMPLE);
        waitFor("maven-was-called");
        assertFalse(remains().isEmpty());

        send(signal, GROUP, process);

        assertTrue(process.waitFor(20, TimeUnit.SECONDS));
        assertNotEquals(0, process.exitValue());
        assertEquals(List.of(), remains());
    }

    /** Only the shell receives the signal, while it waits for the token. It then goes on until this command has ended. */
    @ParameterizedTest
    @CsvSource({"sh, TERM", "sh, INT", "sh, HUP", "bash, TERM", "bash, INT", "bash, HUP"})
    void mavenIsNotCalledAfterASignal(String shell, String signal) throws Exception {
        assertNotEquals(0, exitAfterASignalForTheShell(shell, signal, EXAMPLE));

        assertFalse(wasCalled());
        assertEquals(List.of(), remains());
    }

    /** With a single trap for the end and the signals, the script deletes the token and goes on. */
    @ParameterizedTest
    @ValueSource(strings = {"sh", "bash"})
    void aSingleTrapIsNotEnough(String shell) throws Exception {
        String wrong = EXAMPLE.replace(" EXIT\ntrap 'exit 1' HUP INT TERM", " EXIT HUP INT TERM");
        assertNotEquals(EXAMPLE, wrong);

        exitAfterASignalForTheShell(shell, "TERM", wrong);

        assertTrue(wasCalled());
    }

    private int exitAfterASignalForTheShell(String shell, String signal, String text) throws Exception {
        job.shell(shell)
                .program("mvn", "touch \"$checkout/../maven-was-called\"")
                .program("get-id-token", """
                        touch "$checkout/../token-is-requested"
                        while ! test -e "$checkout/../go-on"; do sleep 0.05; done
                        echo invented-token""");
        Process process = start(text);
        waitFor("token-is-requested");
        send(signal, "", process);
        Files.createFile(folder.resolve("job/go-on"));
        assertTrue(process.waitFor(20, TimeUnit.SECONDS));
        return process.exitValue();
    }

    private Process start(String text) throws Exception {
        List<Step> steps = Examples.steps(Platform.OTHER, text);
        Step commands = steps.get(steps.size() - 1);
        assertEquals(Kind.COMMANDS, commands.kind());
        assertEquals(0, job.run(steps.subList(0, steps.size() - 1)));
        return job.start(commands);
    }

    private static void send(String signal, String group, Process process) throws Exception {
        Process kill = new ProcessBuilder("kill", "-s", signal, "--", group + process.pid())
                .inheritIO()
                .start();
        assertEquals(0, kill.waitFor());
    }

    private void waitFor(String file) throws InterruptedException {
        long end = System.nanoTime() + Duration.ofSeconds(20).toNanos();
        while (!Files.exists(folder.resolve("job").resolve(file))) {
            assertTrue(System.nanoTime() < end, () -> file + " is missing: " + job.output());
            Thread.sleep(20);
        }
    }

    private boolean wasCalled() {
        return Files.exists(folder.resolve("job/maven-was-called"));
    }

    /** What is left in the folder for temporary files. */
    private List<Path> remains() throws IOException {
        try (Stream<Path> files = Files.list(folder.resolve("job/tmp"))) {
            return files.toList();
        }
    }
}
