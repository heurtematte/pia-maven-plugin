package org.eclipse.csi.pia.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.lang.reflect.Modifier;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CopyOnWriteArrayList;
import org.eclipse.csi.pia.identity.IdentityToken;
import org.eclipse.csi.pia.identity.TokenFailure;
import org.eclipse.csi.pia.identity.TokenSource;
import org.eclipse.csi.pia.mock.MockAnswer;
import org.eclipse.csi.pia.mock.MockPia;
import org.eclipse.csi.pia.mock.Tokens;
import org.eclipse.csi.pia.service.Outcome.Category;
import org.eclipse.csi.pia.service.Outcome.Result;
import org.eclipse.csi.pia.transport.ProxySetting;
import org.eclipse.csi.pia.transport.Transport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** FR-007 and FR-023, and the border between an unchecked value and a token. */
class PiaClientTest {
    private static final SbomUpload UPLOAD = new SbomUpload("a", "1", true, new byte[] {'{', '}'});
    private static final String STORED = "{\"polling_url\":\"https://sbom.example.org/1\"}";

    /** The limits are long, so that a slow machine does not change a result. */
    private static Transport transport(ProxySetting proxy) {
        return new Transport(Duration.ofSeconds(20), Duration.ofSeconds(20), any -> Optional.ofNullable(proxy));
    }

    private static IdentityToken checked(String token) throws TokenFailure {
        return TokenSource.choose(Optional.of("env:TOKEN"), Map.of("TOKEN", token), Path.of(""), transport(null), true)
                .obtain(MockPia.AUDIENCE);
    }

    private static Outcome send(String endpoint, ProxySetting proxy) throws TokenFailure {
        return new PiaClient(endpoint, transport(proxy)).send(checked(Tokens.token(MockPia.AUDIENCE)), UPLOAD);
    }

    @ParameterizedTest
    @CsvSource({
        "'',          /v1/upload/sbom",
        "/,           /v1/upload/sbom",
        "/below/path, /below/path/v1/upload/sbom",
        "/below/,     /below/v1/upload/sbom"
    })
    void addsThePathOfTheService(String end, String path) throws Exception {
        MockPia mock = MockPia.shared();

        assertEquals(
                Result.ACCEPTED, send(mock.address("client-path") + end, null).result());

        assertEquals(
                "/client-path" + path, mock.part("client-path").uploads().get(0).path());
        mock.part("client-path").reset();
    }

    @ParameterizedTest
    @CsvSource({
        "https://pia.example.org/v1/upload/sbom,        https://pia.example.org",
        "https://pia.example.org/v1/upload/sbom/,       https://pia.example.org",
        "https://pia.example.org//v1/upload/sbom,       https://pia.example.org",
        "https://pia.example.org/below/v1/upload/sbom,  https://pia.example.org/below"
    })
    void recognizesAnAddressWithThePath(String endpoint, String base) {
        assertEquals(
                "it already contains the path of the service, which the plugin adds itself. Use \"" + base + "\"",
                PiaClient.endpointProblem(endpoint, false, SbomUpload.PATH));
    }

    @ParameterizedTest
    @CsvSource({
        "https://pia.example.org,                 false, ''",
        "https://pia.example.org/v1/,             false, ''",
        "http://127.0.0.1:8080,                   true,  ''",
        "https://pia.example.org/?a=b,            false, it contains a query",
        "https://a:b@pia.example.org/v1/upload/sbom, false, 'it contains a user name or a password, which must not be there'"
    })
    void offersTheRulesForAnAddress(String endpoint, boolean allowHttp, String problem) {
        assertEquals(problem, PiaClient.endpointProblem(endpoint, allowHttp, SbomUpload.PATH));
    }

    @Test
    void offersTheCheckForTracesWithTheToken() {
        String property = "jdk.httpclient.HttpClient.log";
        String before = System.getProperty(property);
        System.setProperty(property, "headers");
        try {
            assertTrue(PiaClient.tracesWithTheToken().contains(property));
        } finally {
            if (before == null) {
                System.clearProperty(property);
            } else {
                System.setProperty(property, before);
            }
        }
    }

    /** Both cases take 3 or 13 seconds because of the real pauses, so they run at the same time. */
    @Test
    void repeatsOnlyAMissingConnection() {
        CompletableFuture.allOf(
                        run(PiaClientTest::reachesAServerThatStartsLate),
                        run(PiaClientTest::givesUp),
                        run(PiaClientTest::givesUpAfterTheTimeLimit))
                .join();
    }

    private static CompletableFuture<Void> run(Callable<Void> check) {
        return CompletableFuture.runAsync(
                () -> {
                    try {
                        check.call();
                    } catch (Exception e) {
                        throw new CompletionException(e);
                    }
                },
                PiaClientTest::inItsOwnThread);
    }

    /** The threads that Java shares are too few on a small computer, and the cases would wait for each other. */
    private static void inItsOwnThread(Runnable task) {
        new Thread(task).start();
    }

    private static int freePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            return socket.getLocalPort();
        }
    }

    private static Void reachesAServerThatStartsLate() throws Exception {
        int port = freePort();
        String token = Tokens.token(MockPia.AUDIENCE);
        IdentityToken checked = checked(token);
        CompletableFuture<Outcome> call = CompletableFuture.supplyAsync(
                () -> new PiaClient("http://127.0.0.1:" + port, transport(null)).send(checked, UPLOAD),
                PiaClientTest::inItsOwnThread);
        Thread.sleep(1500);
        List<String> received = new CopyOnWriteArrayList<>();
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 0);
        server.createContext("/", exchange -> {
            received.add(exchange.getRequestHeaders().getFirst("Authorization"));
            exchange.getRequestBody().readAllBytes();
            exchange.sendResponseHeaders(200, STORED.length());
            exchange.getResponseBody().write(STORED.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            exchange.close();
        });
        server.start();
        try {
            Outcome outcome = call.join();
            assertEquals(Result.ACCEPTED, outcome.result());
            assertEquals(2, outcome.attempts());
            assertEquals(List.of("Bearer " + token), received);
        } finally {
            server.stop(0);
        }
        return null;
    }

    private static Void givesUp() throws Exception {
        ProxySetting proxy = new ProxySetting("127.0.0.1", freePort(), "", "");
        CompletableFuture<Void> direct = run(() -> {
            Outcome outcome = send("http://127.0.0.1:" + freePort(), proxy);
            assertNoConnection(outcome);
            assertEquals("", outcome.proxy(), "A loopback address uses no proxy");
            return null;
        });
        Outcome outcome = send("https://pia.example.org", proxy);
        assertNoConnection(outcome);
        assertEquals("\"127.0.0.1:" + proxy.port() + "\"", outcome.proxy());
        direct.join();
        return null;
    }

    private static Void givesUpAfterTheTimeLimit() throws Exception {
        MockPia mock = MockPia.shared();
        mock.proxy().host("client-slow").delay(Duration.ofSeconds(3));
        ProxySetting proxy = new ProxySetting("127.0.0.1", mock.proxyPort(), "", "");
        Transport transport = new Transport(Duration.ofMillis(300), Duration.ofSeconds(1), any -> Optional.of(proxy));

        Outcome outcome = new PiaClient("https://client-slow.pia.example.org", transport)
                .send(checked(Tokens.token(MockPia.AUDIENCE)), UPLOAD);

        assertEquals(Result.NOT_PUBLISHED, outcome.result());
        assertEquals("there was no connection within the time limit", outcome.failure());
        assertEquals(3, outcome.attempts());
        return null;
    }

    @Test
    void doesNotGoOnIfSomebodyStopsTheBuild() throws Exception {
        IdentityToken token = checked(Tokens.token(MockPia.AUDIENCE));
        String endpoint = "http://127.0.0.1:" + freePort();
        Thread.currentThread().interrupt();

        Outcome outcome = new PiaClient(endpoint, transport(null)).send(token, UPLOAD);

        assertTrue(Thread.interrupted());
        assertEquals("the build was stopped", outcome.failure());
        assertEquals(1, outcome.attempts());
    }

    private static void assertNoConnection(Outcome outcome) {
        assertEquals(Category.TRANSPORT_ERROR, outcome.category());
        assertEquals(Result.NOT_PUBLISHED, outcome.result());
        assertEquals("there was no connection", outcome.failure());
        assertEquals(3, outcome.attempts());
        assertFalse(outcome.serverMayHaveToken());
    }

    @Test
    void neverRepeatsWhatAServerMayHaveReceived() throws Exception {
        MockPia mock = MockPia.shared();
        MockPia.Part part = mock.part("client-once");
        for (MockAnswer answer : List.of(
                MockAnswer.of(429, "").header("Retry-After", "0"),
                MockAnswer.of(503, "").header("Retry-After", "0"),
                MockAnswer.of(407, "").header("Proxy-Authenticate", "Basic realm=\"a\""),
                MockAnswer.cutAfter(0),
                MockAnswer.cutAfterTheRequest())) {
            part.answerUploads(answer);

            assertEquals(1, send(mock.address("client-once"), null).attempts());

            assertEquals(1, part.begunUploads());
            part.reset();
        }
    }

    @Test
    void neverRepeatsACallWithALateAnswer() throws Exception {
        MockPia mock = MockPia.shared();
        MockPia.Part part = mock.part("client-late");
        part.answerUploads(MockAnswer.of(200, STORED).after(Duration.ofSeconds(4)));
        Transport transport = new Transport(Duration.ofSeconds(20), Duration.ofSeconds(1), any -> Optional.empty());

        Outcome outcome = new PiaClient(mock.address("client-late"), transport)
                .send(checked(Tokens.token(MockPia.AUDIENCE)), UPLOAD);

        assertEquals("there was no complete answer within the time limit", outcome.failure());
        assertEquals(1, outcome.attempts());
        assertEquals(1, part.begunUploads());
        part.reset();
    }

    /** Nobody outside of the package {@code identity} can create a token, so the client gets only a checked one. */
    @Test
    void takesOnlyACheckedToken() {
        assertEquals(0, IdentityToken.class.getConstructors().length);
        assertTrue(Modifier.isFinal(IdentityToken.class.getModifiers()));
    }

    @ParameterizedTest
    @ValueSource(ints = {200, 401, 500})
    void forgetsTheTokenAfterTheCall(int status) throws Exception {
        MockPia mock = MockPia.shared();
        mock.part("client-forgets").answerUploads(MockAnswer.of(status, STORED));
        IdentityToken token = checked(Tokens.token(MockPia.AUDIENCE));

        new PiaClient(mock.address("client-forgets"), transport(null)).send(token, UPLOAD);

        assertThrows(IllegalStateException.class, token::value);
    }
}
