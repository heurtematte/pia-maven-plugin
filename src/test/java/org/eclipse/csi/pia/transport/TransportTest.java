package org.eclipse.csi.pia.transport;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublisher;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Flow;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import org.eclipse.csi.pia.mock.ConnectionCounter;
import org.eclipse.csi.pia.mock.MockAnswer;
import org.eclipse.csi.pia.mock.MockPia;
import org.eclipse.csi.pia.mock.MockProxy;
import org.eclipse.csi.pia.transport.Answer.Failure;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.Timeout;

/** research.md, R12, R14 and R16, and for an error in a thread of the client R18. */
class TransportTest {
    private static final Duration LONG = Duration.ofSeconds(20);
    private static final Duration SHORT = Duration.ofMillis(500);
    private static final Map<String, String> HEADERS = Map.of("Authorization", "Bearer abc", "Accept", "text/plain");
    private static final Predicate<Answer> NEVER = answer -> false;
    private static final Predicate<Answer> NOT_COMPLETE = answer -> answer.failure() != Failure.NONE;

    private MockPia mock;
    private MockPia.Part part;
    private String label;
    private URI address;

    @BeforeEach
    void startMock(TestInfo test) throws IOException {
        mock = MockPia.shared();
        label = "transport-" + test.getTestMethod().orElseThrow().getName().toLowerCase(Locale.ROOT);
        part = mock.part(label);
        address = URI.create(mock.address(label) + "/v1/upload/sbom");
    }

    private static Transport direct(Duration connection, Duration answer) {
        return new Transport(connection, answer, any -> Optional.empty());
    }

    private static Answer post(Transport transport, URI address) {
        return transport
                .post(address, HEADERS, () -> BodyPublishers.ofString("{}"), NEVER)
                .last();
    }

    @Test
    void sendsOnlyWhatTheCallerSays() throws IOException {
        try (RawServer server = RawServer.answering("HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nok")) {
            URI raw = server.address("http");
            Transport transport = direct(LONG, LONG);

            Answer posted = post(transport, raw);
            Answer got = transport.get(raw, HEADERS, NEVER).last();

            assertArrayEquals("ok".getBytes(StandardCharsets.UTF_8), posted.body());
            assertEquals(200, got.status());
            String host = "host: " + raw.getAuthority();
            assertEquals(
                    List.of(
                            List.of(
                                    "POST /path?a=b HTTP/1.1",
                                    "accept: text/plain",
                                    "authorization: Bearer abc",
                                    "content-length: 2",
                                    host,
                                    "user-agent: pia-maven-plugin"),
                            List.of(
                                    "GET /path?a=b HTTP/1.1",
                                    "accept: text/plain",
                                    "authorization: Bearer abc",
                                    "content-length: 0",
                                    host,
                                    "user-agent: pia-maven-plugin")),
                    server.requests().stream().map(TransportTest::sortedLines).toList());
        }
    }

    /** The request line, and the headers in alphabetical order with names in lower case. */
    private static List<String> sortedLines(String head) {
        List<String> lines = head.strip().lines().toList();
        List<String> sorted = new ArrayList<>(List.of(lines.get(0)));
        lines.stream()
                .skip(1)
                .map(line -> line.substring(0, line.indexOf(':')).toLowerCase(Locale.ROOT)
                        + line.substring(line.indexOf(':')))
                .sorted()
                .forEach(sorted::add);
        return sorted;
    }

    /** The printed form of a record shows all of its fields by default. */
    @Test
    void printsNoTextOfTheServer() {
        Answer answer =
                new Answer(true, 302, "id-abc", "https://abc", new byte[0], false, Optional.empty(), Failure.NONE);

        assertEquals("answer with the status 302 (its content is not shown)", answer.toString());
    }

    @Test
    void usesANewConnectionForEachCall() throws IOException {
        AtomicInteger connections = new AtomicInteger();
        try (RawServer server = new RawServer((self, client) -> {
            connections.incrementAndGet();
            while (self.readHead(client)) {
                client.getOutputStream()
                        .write("HTTP/1.1 200 OK\r\nContent-Length: 0\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
            }
        })) {
            Transport transport = direct(LONG, LONG);

            assertEquals(
                    200,
                    transport
                            .get(server.address("http"), Map.of(), NEVER)
                            .last()
                            .status());
            assertEquals(
                    200,
                    transport
                            .get(server.address("http"), Map.of(), NEVER)
                            .last()
                            .status());

            assertEquals(2, connections.get());
        }
    }

    @Test
    void returnsAnAnswerWithItsHeaders() {
        part.answerUploads(MockAnswer.of(502, "a text").header("X-Request-ID", "0123456789abcdef"));

        Answer answer = post(direct(LONG, LONG), address);

        assertTrue(answer.bodyRequested());
        assertEquals(502, answer.status());
        assertEquals("0123456789abcdef", answer.requestId());
        assertEquals("", answer.location());
        assertArrayEquals("a text".getBytes(StandardCharsets.UTF_8), answer.body());
        assertFalse(answer.cut());
        assertEquals(Failure.NONE, answer.failure());
    }

    @Test
    void followsNoRedirect() {
        String target = mock.address(label) + "/other";
        for (int status : new int[] {301, 302, 303, 307, 308}) {
            part.answerUploads(MockAnswer.redirect(status, target));

            Answer answer = post(direct(LONG, LONG), address);

            assertEquals(status, answer.status());
            assertEquals(target, answer.location());
        }
        assertEquals(List.of(), part.otherRequests());
        assertEquals(5, part.begunUploads());
    }

    @Test
    void readsAtMost64KiBOfAnAnswer() {
        String longest = "a".repeat(65_536);
        part.answerUploads(MockAnswer.of(200, longest), MockAnswer.of(200, longest + "b"), MockAnswer.endless(500));

        Answer complete = post(direct(LONG, LONG), address);
        Answer oneMore = post(direct(LONG, LONG), address);
        Answer endless = post(direct(LONG, LONG), address);

        assertEquals(65_536, complete.body().length);
        assertFalse(complete.cut());
        assertEquals(65_536, oneMore.body().length);
        assertTrue(oneMore.cut());
        assertEquals(65_536, endless.body().length);
        assertTrue(endless.cut());
        assertEquals(500, endless.status());
    }

    @Test
    void doesNotTakeAnAnswerThatBreaksOffForACompleteOne() {
        part.answerUploads(MockAnswer.cutInside(200, "{\"polling_url\":\"https://sbom.example.org/\"}"));

        Answer answer = post(direct(LONG, LONG), address);

        assertEquals(Failure.LOST, answer.failure());
        assertEquals(0, answer.status());
        assertEquals(0, answer.body().length);
        assertTrue(answer.bodyRequested());
    }

    /** A server that accepts the connection, but never answers the beginning of TLS. */
    @Test
    @Timeout(15)
    void limitsTheTimeForTheConnection() throws Exception {
        CompletableFuture<Void> closed = new CompletableFuture<>();
        try (RawServer silent = new RawServer((self, client) -> {
            client.getInputStream().readAllBytes();
            closed.complete(null);
        })) {
            Answer answer = post(direct(SHORT, LONG), silent.address("https"));

            assertEquals(Failure.CONNECT_LIMIT, answer.failure());
            assertFalse(answer.bodyRequested());
            // The plugin has given up the call. It has not only stopped to wait for it.
            closed.get(5, TimeUnit.SECONDS);
        }
    }

    @Test
    @Timeout(15)
    void limitsTheTimeForTheAnswer() throws Exception {
        part.answerUploads(
                MockAnswer.of(200, "late").after(LONG),
                MockAnswer.slowly(200, "a".repeat(1000), Duration.ofMillis(100)));

        for (int i = 0; i < 2; i++) {
            Answer answer = post(direct(LONG, SHORT), address);

            assertEquals(Failure.ANSWER_LIMIT, answer.failure());
            assertTrue(answer.bodyRequested());
        }
        // The calls have ended too. Otherwise this waits until the time limit of the test.
        while (Thread.getAllStackTraces().keySet().stream()
                .anyMatch(thread -> thread.getName().equals("pia-maven-plugin"))) {
            Thread.sleep(50);
        }
    }

    /** The limit for the connection does not count for the answer. */
    @Test
    void waitsLongerForTheAnswerThanForTheConnection() {
        part.answerUploads(MockAnswer.of(200, "late").after(Duration.ofMillis(1500)));

        assertEquals(200, post(direct(Duration.ofSeconds(1), LONG), address).status());
    }

    /** Another plugin of the build can keep all threads busy that the whole Java process shares. */
    @Test
    void needsNoThreadThatOtherPluginsShare() throws Exception {
        CountDownLatch end = new CountDownLatch(1);
        for (int i = 0; i < 2 * ForkJoinPool.getCommonPoolParallelism(); i++) {
            ForkJoinPool.commonPool().execute(() -> {
                try {
                    end.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
        }
        try {
            part.answerUploads(MockAnswer.of(200, "ok"), MockAnswer.of(200, "ok"));
            URI remote = URI.create("https://" + label + ".pia.example.org/" + label + "/v1/upload/sbom");

            assertEquals(200, post(direct(LONG, LONG), address).status());
            assertEquals(
                    200,
                    mock.tls()
                            .whileTrusted(() -> post(throughProxy(LONG), remote))
                            .status());
            assertEquals(
                    Failure.NO_CONNECTION,
                    post(direct(Duration.ofSeconds(5), LONG), URI.create("http://127.0.0.1:1"))
                            .failure());
        } finally {
            end.countDown();
        }
    }

    /** The pauses are real ones, so all cases run at the same time. */
    @Test
    void triesThreeTimesWithPausesIfTheCallerAllowsIt() throws Exception {
        URI nobody = URI.create("http://127.0.0.1:" + unusedPort());
        AtomicInteger bodies = new AtomicInteger();
        part.answerUploads(
                MockAnswer.of(503, ""), MockAnswer.of(503, ""), MockAnswer.of(503, ""), MockAnswer.of(200, ""));
        MockPia.Part recovers = mock.part(label + "-recovers");
        recovers.answerUploads(MockAnswer.of(503, ""), MockAnswer.of(200, ""));
        URI recovering = URI.create(mock.address(label + "-recovers") + "/v1/upload/sbom");

        CompletableFuture<Timed> refused = timed(nobody, bodies, NOT_COMPLETE);
        CompletableFuture<Timed> busy = timed(address, new AtomicInteger(), answer -> answer.status() == 503);
        CompletableFuture<Timed> back = timed(recovering, new AtomicInteger(), answer -> answer.status() == 503);
        CompletableFuture<Timed> once = timed(nobody, new AtomicInteger(), NEVER);

        assertEquals(new Timed(Failure.NO_CONNECTION, 0, 3, 13), refused.get());
        assertEquals(3, bodies.get(), "each attempt needs a body of its own");
        assertEquals(new Timed(Failure.NONE, 503, 3, 13), busy.get());
        assertEquals(3, part.begunUploads());
        assertEquals(new Timed(Failure.NONE, 200, 2, 3), back.get());
        assertEquals(2, recovers.begunUploads());
        assertEquals(new Timed(Failure.NO_CONNECTION, 0, 1, 0), once.get());
    }

    private record Timed(Failure failure, int status, int number, long seconds) {}

    private static CompletableFuture<Timed> timed(URI address, AtomicInteger bodies, Predicate<Answer> repeat) {
        return CompletableFuture.supplyAsync(
                () -> {
                    long start = System.nanoTime();
                    Attempts attempts = direct(LONG, LONG)
                            .post(
                                    address,
                                    HEADERS,
                                    () -> {
                                        bodies.incrementAndGet();
                                        return BodyPublishers.ofString("{}");
                                    },
                                    repeat);
                    long seconds = Duration.ofNanos(System.nanoTime() - start).toSeconds();
                    Answer last = attempts.last();
                    return new Timed(last.failure(), last.status(), attempts.number(), seconds);
                },
                task -> new Thread(task).start());
    }

    private static int unusedPort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    @Test
    @Timeout(15)
    void stopsWhenMavenIsInterrupted() throws Exception {
        part.answerUploads(MockAnswer.of(503, ""), MockAnswer.of(200, "").after(LONG));
        // In the pause after the first attempt, and while it waits for an answer.
        for (Predicate<Answer> repeat : List.<Predicate<Answer>>of(answer -> true, NEVER)) {
            CompletableFuture<Attempts> result = new CompletableFuture<>();
            CompletableFuture<Boolean> stillInterrupted = new CompletableFuture<>();
            Thread maven = new Thread(() -> {
                result.complete(direct(LONG, LONG).post(address, HEADERS, () -> BodyPublishers.ofString("{}"), repeat));
                stillInterrupted.complete(Thread.currentThread().isInterrupted());
            });
            maven.start();
            Thread.sleep(1000);
            maven.interrupt();

            assertEquals(Failure.INTERRUPTED, result.get().last().failure());
            assertEquals(1, result.get().number());
            assertTrue(result.get().last().bodyRequested());
            assertTrue(stillInterrupted.get());
        }
        assertEquals(2, part.begunUploads());
    }

    @Test
    void usesTheProxyOfMavenWithoutALogin() throws Exception {
        MockProxy.Host host = mock.proxy().host(label);
        URI remote = URI.create("https://" + label + ".pia.example.org/" + label + "/v1/upload/sbom");

        Answer answer = mock.tls().whileTrusted(() -> post(throughProxy(LONG), remote));

        assertEquals(Failure.NONE, answer.failure());
        assertEquals(1, part.begunUploads());
        assertEquals(1, host.requests().size());
        String request = host.requests().get(0);
        assertTrue(request.startsWith("CONNECT " + remote.getHost() + ":443 HTTP/1.1\r\n"), request);
        assertFalse(request.toLowerCase(Locale.ROOT).contains("authorization"), request);
        assertFalse(request.contains("Bearer"), request);
    }

    private Transport throughProxy(Duration connection) {
        return new Transport(
                connection, LONG, any -> Optional.of(new ProxySetting("127.0.0.1", mock.proxyPort(), "", "")));
    }

    /** Nothing has left the machine, because the client never had a connection to the server. */
    @Test
    void tellsARefusalOfTheProxyFromAnAnswerOfTheServer() {
        MockProxy.Host host = mock.proxy().host(label);
        URI remote = URI.create("https://" + label + ".pia.example.org/" + label + "/v1/upload/sbom");

        host.refuse(403);
        Answer refused = post(throughProxy(LONG), remote);
        assertEquals(Failure.NO_CONNECTION, refused.failure());
        assertFalse(refused.bodyRequested());

        host.reset();
        host.requireLogin("user:password");
        Answer login = post(throughProxy(LONG), remote);
        assertEquals(407, login.status());
        assertEquals(Failure.NONE, login.failure());
        assertFalse(login.bodyRequested());
        assertEquals(0, login.body().length);

        host.reset();
        host.delay(Duration.ofSeconds(3));
        Answer late = post(throughProxy(SHORT), remote);
        assertEquals(Failure.CONNECT_LIMIT, late.failure());
        assertFalse(late.bodyRequested());

        part.answerUploads(MockAnswer.of(407, ""));
        Answer server = post(direct(LONG, LONG), address);
        assertEquals(407, server.status());
        assertTrue(server.bodyRequested());
        assertEquals(1, part.begunUploads());
    }

    /** The proxy of the Java process is not that of Maven, and a loopback address never uses one. */
    @Test
    void usesNoOtherProxy() throws Exception {
        ProxySelector before = ProxySelector.getDefault();
        try (ConnectionCounter proxy = new ConnectionCounter(0)) {
            InetSocketAddress wrong = new InetSocketAddress("127.0.0.1", proxy.port());
            ProxySelector.setDefault(ProxySelector.of(wrong));
            HttpRequest request = HttpRequest.newBuilder(address).build();
            assertThrows(IOException.class, () -> HttpClient.newHttpClient().send(request, BodyHandlers.discarding()));
            int connections = proxy.connections();
            assertTrue(connections > 0, "an ordinary client has to use the proxy of the Java process");

            assertEquals(401, post(direct(LONG, LONG), address).status());
            Transport careless =
                    new Transport(LONG, LONG, any -> Optional.of(new ProxySetting("127.0.0.1", proxy.port(), "", "")));
            assertEquals(401, post(careless, address).status());

            assertEquals(connections, proxy.connections());
        } finally {
            ProxySelector.setDefault(before);
        }
    }

    /** Such as a lack of memory: no call that failed for a known reason, so it is not repeated. */
    @Test
    void passesOnAnErrorInAThreadOfTheClient() {
        for (boolean inLength : new boolean[] {true, false}) {
            Error error = new StackOverflowError();
            AtomicInteger bodies = new AtomicInteger();

            Error thrown = assertThrows(
                    StackOverflowError.class,
                    () -> direct(LONG, Duration.ofSeconds(5))
                            .post(
                                    address,
                                    HEADERS,
                                    () -> {
                                        bodies.incrementAndGet();
                                        return new Failing(error, inLength);
                                    },
                                    answer -> true));

            assertSame(error, thrown);
            assertEquals(1, bodies.get());
        }
    }

    @Test
    void takesAnExceptionInAThreadOfTheClientForALostAnswer() {
        for (boolean inLength : new boolean[] {true, false}) {
            Answer answer = direct(LONG, LONG)
                    .post(address, HEADERS, () -> new Failing(new IllegalStateException("text"), inLength), NEVER)
                    .last();

            assertEquals(Failure.LOST, answer.failure());
            assertTrue(answer.bodyRequested());
        }
    }

    /** A body that fails when the client asks for its length or for its content. */
    private record Failing(Throwable reason, boolean inLength) implements BodyPublisher {
        @Override
        public long contentLength() {
            if (inLength) {
                fail();
            }
            return 10;
        }

        @Override
        public void subscribe(Flow.Subscriber<? super ByteBuffer> subscriber) {
            fail();
        }

        private void fail() {
            if (reason instanceof Error error) {
                throw error;
            }
            throw (RuntimeException) reason;
        }
    }
}
