package org.eclipse.csi.pia.publish;

import static org.eclipse.csi.pia.publish.Values.entry;
import static org.eclipse.csi.pia.publish.Values.own;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.eclipse.csi.pia.mock.MockAnswer;
import org.eclipse.csi.pia.publish.Publication.State;
import org.eclipse.csi.pia.publish.Values.Settings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * SEC-015b and messages.md, "An error that nobody has foreseen", at each step of a run with three SBOMs. Nothing in the
 * plugin helps this test: the console and the variables of the job, which it gets from outside, throw the error.
 */
class UnforeseenErrorTest extends CompletePublication {
    private static final String STORED = "The SBOM may have been stored.";
    private static final String NOTHING_SENT = "No SBOM was sent, and no token was obtained.";

    private int badToken;
    private Throwable error;
    private long size;

    static Stream<Throwable> errors() {
        return Stream.of(
                new IllegalStateException(TOKEN, new IllegalArgumentException(TOKEN)),
                new OutOfMemoryError(TOKEN),
                new StackOverflowError(TOKEN),
                new NoClassDefFoundError(TOKEN));
    }

    /** Variables of which one cannot be read when the plugin asks for the token with this number. */
    private Map<String, String> variables() {
        return new HashMap<>(Map.of("PIA_ID_TOKEN", TOKEN)) {
            private static final long serialVersionUID = 1L;
            private int number;

            @Override
            public String getOrDefault(Object name, String other) {
                if (name.equals("PIA_ID_TOKEN") && ++number == badToken) {
                    raise(error);
                }
                return super.getOrDefault(name, other);
            }
        };
    }

    private Settings threeSboms() throws IOException {
        for (String each : List.of("a", "b", "c")) {
            size = Files.size(sbom(each + ".json", each, "1.1.0"));
        }
        return project()
                .entries(Stream.of("a", "b", "c")
                        .map(each -> entry(each.charAt(0), own("file", each + ".json"), own("productName", each)))
                        .toArray(SbomEntry[]::new));
    }

    private String at(String beginningOfTheLine, Throwable reason) throws IOException {
        failAt(beginningOfTheLine, reason);
        return failure(threeSboms());
    }

    /** What the message has at every step. The result is that of the second SBOM. */
    private void check(String message, Throwable reason, String step, int uploads) {
        assertTrue(message.startsWith("Step \"" + step + "\" failed because of an unexpected error.\n"), message);
        assertContains(
                message,
                "\nError: " + reason.getClass().getName() + " at org.eclipse.csi.pia.",
                "Its text is not shown, because it could contain a secret.");
        boolean memory = reason instanceof OutOfMemoryError;
        assertEquals(memory, message.contains("MAVEN_OPTS=-Xmx2g"), message);
        assertEquals(memory, message.contains("It may use "), message);
        assertEquals(memory, message.contains("The SBOMs that the plugin has read so far have"), message);
        assertEquals(!memory, message.contains("Report this error to the developers of the plugin."), message);
        assertEquals(uploads, pia.begunUploads());
    }

    private void checkSbom(String message, String result, String ofTheThird) {
        assertContains(
                message,
                "\nSBOM: \"b.json\" (" + size + " bytes), \"b\" \"1.1.0\". Result: " + result + ".\n",
                "\nResult of each selected SBOM:\n  \"a.json\", \"a\" \"1.1.0\": accepted\n  \"b.json\", \"b\" \"1.1.0\": "
                        + result + "\n  \"c.json\", \"c\" \"1.1.0\": " + ofTheThird + "\nA new run");
        assertLacks(message, NOTHING_SENT);
        boolean unknown = result.equals("unknown");
        assertEquals(unknown, message.contains(STORED), message);
        assertEquals(unknown, message.contains("whether the SBOM has been stored"), message);
        assertEquals(State.STOPPED, publication.state());
    }

    @ParameterizedTest
    @MethodSource("errors")
    void duringTheChecks(Throwable reason) throws Exception {
        String message = at("Publishing 3 SBOMs", reason);

        check(message, reason, "check the configuration and the SBOMs", 0);
        assertContains(message, NOTHING_SENT);
        assertLacks(message, "Result", STORED, "The plugin was reading");
        assertEquals(reason instanceof OutOfMemoryError, message.contains("so far have " + 3 * size + " bytes"));
        assertEquals(State.REFUSED, publication.state());
    }

    /** Nothing has begun with the first SBOM yet, so its result is no question. */
    @ParameterizedTest
    @MethodSource("errors")
    void whileTheProxiesArePrepared(Throwable reason) throws Exception {
        noClient = Optional.of(reason);

        String message = failure(threeSboms());

        check(message, reason, "check the configuration and the SBOMs", 0);
        assertContains(message, NOTHING_SENT);
        assertLacks(message, "Result", STORED);
        assertEquals(State.REFUSED, publication.state());
    }

    @ParameterizedTest
    @MethodSource("errors")
    void whileATokenIsObtained(Throwable reason) throws Exception {
        badToken = 2;
        error = reason;
        environment = variables();

        String message = failure(threeSboms());

        check(message, reason, "obtain a token", 1);
        checkSbom(message, "not published", "not attempted");
        assertLacks(message, "has received the token");
    }

    @ParameterizedTest
    @MethodSource("errors")
    void whileAnSbomIsSent(Throwable reason) throws Exception {
        String message = at("Sending SBOM 2", reason);

        check(message, reason, "send the SBOM to PIA", 1);
        checkSbom(message, "unknown", "not attempted");
        assertContains(message, "The address " + endpoint.value() + " has received the token or may have received it.");
    }

    @ParameterizedTest
    @MethodSource("errors")
    void afterTheAnswerOfPia(Throwable reason) throws Exception {
        String message = at("Accepted by PIA: \"b\"", reason);

        check(message, reason, "send the SBOM to PIA", 2);
        checkSbom(message, "accepted", "not attempted");
        assertLacks(message, "has received the token");
    }

    /** The answer decides, although nobody could read about it. */
    @ParameterizedTest
    @MethodSource("errors")
    void afterARefusal(Throwable reason) throws Exception {
        pia.answerUploads(
                MockAnswer.of(200, "{\"polling_url\": \"https://sbom.example.org/x\"}"), MockAnswer.of(400, "{}"));

        String message = at("Status 400", reason);

        check(message, reason, "send the SBOM to PIA", 2);
        checkSbom(message, "not published", "not attempted");
        assertContains(message, "The address " + endpoint.value() + " has received the token or may have received it.");
    }

    @ParameterizedTest
    @MethodSource("errors")
    void whileTheSummaryIsWritten(Throwable reason) throws Exception {
        String message = at("Result of each selected SBOM", reason);

        check(message, reason, "write the summary", 3);
        assertContains(message, "\nPIA has accepted every SBOM that was to be sent.\n", "\"c\" \"1.1.0\": accepted");
        assertLacks(message, NOTHING_SENT, STORED);
        assertEquals(State.STOPPED, publication.state());
    }

    /** The plugin keeps 1 MB for the message, because another part of the process can keep the memory full. */
    @Test
    void hasMemoryForTheMessage() throws Exception {
        Path output = folder.resolve("output.txt");
        Process java = new ProcessBuilder(
                        Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                        "-Xmx32m",
                        "-XX:+UseSerialGC",
                        "-cp",
                        System.getProperty("surefire.test.class.path", System.getProperty("java.class.path")),
                        FullMemory.class.getName(),
                        folder.toString())
                .redirectErrorStream(true)
                .redirectOutput(output.toFile())
                .start();
        assertTrue(java.waitFor(60, TimeUnit.SECONDS));

        String message = Files.readString(output);
        assertContains(
                message,
                "Step \"check the configuration and the SBOMs\" failed because of an unexpected error.",
                NOTHING_SENT,
                "Error: java.lang.OutOfMemoryError.", // Without memory, Java leaves out the trace.
                "MAVEN_OPTS=-Xmx2g");
        assertFalse(message.contains("the message is missing"), message);
    }

    /** A Java process of its own, in which nothing is left when the plugin wants to write its first line. */
    static final class FullMemory {
        private static final List<Object> KEPT = new ArrayList<>(100_000);

        public static void main(String[] arguments) throws IOException {
            Path folder = Path.of(arguments[0]);
            Files.createDirectories(folder.resolve("target"));
            Files.writeString(
                    folder.resolve("target/bom.json"),
                    org.eclipse.csi.pia.samples.Sample.sbomText("my-product", "1.1.0", "1.6"));
            List<ProjectSettings> all = List.of(new Settings(folder).build());
            Build build = new Build(
                    all,
                    Values.known(all),
                    folder,
                    java.util.Optional.empty(),
                    List.of(),
                    false,
                    any -> false,
                    List.of(),
                    new NoCalls());
            Publication publication = new Publication(build, new FullConsole());
            byte[] missing = "the message is missing\n".getBytes(StandardCharsets.UTF_8);
            try {
                publication.run(true);
            } catch (PublicationFailure e) {
                KEPT.clear();
                System.out.println(e.getMessage());
            } catch (Throwable e) {
                System.out.write(missing, 0, missing.length);
                System.out.flush();
            }
        }

        private static final class NoCalls implements Build.Connector {
            @Override
            public org.eclipse.csi.pia.identity.TokenSource tokenSource(ConnectionSettings connection) {
                return org.eclipse.csi.pia.identity.TokenSource.choose(
                        java.util.Optional.empty(), Map.of(), Path.of(""), null, false);
            }

            @Override
            public org.eclipse.csi.pia.service.PiaClient client(
                    ConnectionSettings connection, org.eclipse.csi.pia.identity.TokenSource source) {
                throw new AssertionError();
            }
        }

        private static final class FullConsole implements Console {
            @Override
            public void info(String line) {
                int size = 1024 * 1024;
                while (true) {
                    try {
                        KEPT.add(new byte[size]);
                    } catch (OutOfMemoryError e) {
                        if (size == 0) {
                            throw e;
                        }
                        size /= 2;
                    }
                }
            }

            @Override
            public void warn(String line) {
                // Nothing here is worth a warning.
            }

            @Override
            public void debug(String line) {
                // The memory is still empty.
            }
        }
    }
}
