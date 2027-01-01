package org.eclipse.csi.pia.publish;

import static org.eclipse.csi.pia.publish.Values.own;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.eclipse.csi.pia.identity.TokenSource;
import org.eclipse.csi.pia.mock.MockPia;
import org.eclipse.csi.pia.mock.Tokens;
import org.eclipse.csi.pia.publish.Values.Settings;
import org.eclipse.csi.pia.samples.Sample;
import org.eclipse.csi.pia.service.PiaClient;
import org.eclipse.csi.pia.transport.ProxySetting;
import org.eclipse.csi.pia.transport.Transport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.io.TempDir;

/** Runs complete publications to the mock, with the console, the variables and the proxy of a test. */
abstract class CompletePublication {
    static final String TOKEN = Tokens.token(Values.AUDIENCE);

    @TempDir
    private Path temporary;

    final List<String> lines = new ArrayList<>();
    Map<String, String> environment = new HashMap<>(Map.of("PIA_ID_TOKEN", TOKEN));
    final List<Problem> warnings = new ArrayList<>();
    /** The part of the mock for this test, also the first label of a host behind the proxy. */
    String name;

    Path folder;
    MockPia.Part pia;
    OptionValue endpoint;
    boolean offline;
    /** Why the list of the root project does not count. */
    Optional<String> otherRoot = Optional.empty();

    List<String> leftOutModules = List.of();
    Optional<ProxySetting> proxy = Optional.empty();
    /** The proxies cannot be prepared. */
    Optional<Throwable> noClient = Optional.empty();

    Publication publication;

    private String failingLine;
    private Throwable error;

    @BeforeEach
    void prepare(TestInfo test) throws IOException {
        folder = temporary.toRealPath();
        name = (getClass().getSimpleName() + "-"
                        + test.getTestMethod().orElseThrow().getName())
                .toLowerCase(Locale.ROOT);
        pia = MockPia.shared().part(name);
        pia.reset();
        endpoint = own("endpoint", MockPia.shared().address(name));
    }

    /** The console cannot write a line that begins like this. */
    void failAt(String beginningOfTheLine, Throwable reason) {
        failingLine = beginningOfTheLine;
        error = reason;
    }

    static RuntimeException raise(Throwable reason) {
        if (reason instanceof Error serious) {
            throw serious;
        }
        throw (RuntimeException) reason;
    }

    Path sbom(String file, String productName, String version) throws IOException {
        Path path = folder.resolve(file);
        Files.createDirectories(path.getParent());
        return Files.writeString(path, Sample.sbomText(productName, version, "1.6"));
    }

    /** The project {@code my-product} with the usual SBOM. */
    Settings project() {
        return new Settings(folder).connection(endpoint, own("allowHttpOnLoopback", "true"));
    }

    void publish(Settings... projects) throws PublicationFailure {
        lines.clear();
        List<ProjectSettings> all = Stream.of(projects).map(Settings::build).toList();
        publication = new Publication(
                new Build(
                        all,
                        Values.known(all),
                        folder,
                        otherRoot,
                        leftOutModules,
                        offline,
                        version -> version.endsWith("-SNAPSHOT"),
                        warnings,
                        new Connections()),
                new Lines());
        publication.run(true);
    }

    /** JUnit hands on a lack of memory instead of comparing it, so this method catches everything itself. */
    String failure(Settings... projects) {
        Throwable failure = null;
        try {
            publish(projects);
        } catch (Throwable e) {
            failure = e;
        }
        assertInstanceOf(PublicationFailure.class, failure);
        // Maven prints the message of a cause too.
        assertNull(failure.getCause());
        assertFalse(failure.getMessage().contains(TOKEN), "the message repeats the token");
        return failure.getMessage();
    }

    void shows(String... texts) {
        for (String text : texts) {
            assertTrue(lines.stream().anyMatch(line -> line.contains(text)), () -> text + " is missing in " + lines);
        }
    }

    long count(String text) {
        return lines.stream().filter(line -> line.contains(text)).count();
    }

    static void assertContains(String message, String... parts) {
        for (String part : parts) {
            assertTrue(message.contains(part), () -> part + " is missing in " + message);
        }
    }

    static void assertLacks(String message, String... parts) {
        for (String part : parts) {
            assertFalse(message.contains(part), () -> part + " is in " + message);
        }
    }

    private final class Connections implements Build.Connector {
        @Override
        public TokenSource tokenSource(ConnectionSettings connection) {
            return TokenSource.choose(
                    Optional.of(connection.tokenSource().value()).filter(way -> !way.isEmpty()),
                    environment,
                    folder,
                    transport(connection),
                    true);
        }

        @Override
        public PiaClient client(ConnectionSettings connection, TokenSource source) {
            noClient.ifPresent(CompletePublication::raise);
            return new PiaClient(connection.endpoint().value(), transport(connection));
        }

        private Transport transport(ConnectionSettings connection) {
            return new Transport(connection.connectLimit(), connection.answerLimit(), any -> proxy);
        }
    }

    private final class Lines implements Console {
        @Override
        public void info(String line) {
            add("INFO ", line);
        }

        @Override
        public void warn(String line) {
            add("WARNING ", line);
        }

        @Override
        public void debug(String line) {
            add("DEBUG ", line);
        }

        private void add(String level, String line) {
            if (failingLine != null && line.startsWith(failingLine)) {
                raise(error);
            }
            lines.add(level + line);
        }
    }
}
