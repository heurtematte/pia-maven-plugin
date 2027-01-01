package org.eclipse.csi.pia.mock;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Plays PIA and the token service of a CI platform for the tests, only on 127.0.0.1. It follows
 * contracts/pia-sbom-upload.md and contracts/identity-token.md of the specification 003.
 *
 * <p>The first part of the path names the test, such as {@code http://127.0.0.1:8080/s1-01-direct-call}. Tests that run
 * at the same time therefore do not mix.
 */
public final class MockPia implements AutoCloseable {
    /** The audience that the mock expects in a token. */
    public static final String AUDIENCE = "pia.example.org";

    private static final Pattern UPLOAD = Pattern.compile("(?:/([^/]+)(?:/.*)?)?/v1/upload/sbom");
    private static final Pattern TOKEN = Pattern.compile("(?:/([^/]+)(?:/.*)?)?/token");

    private static final Path FOLDER = Path.of("target", "mock-tls");

    private static MockPia shared;

    /** The ports of the mock. The number 0 stands for any free one. */
    public record Ports(int http, int https, int proxy, int forbidden) {}

    /** A complete upload, as PIA reads it. */
    public record Upload(String path, Map<String, String> headers, Map<String, Object> fields, int status) {
        public String productName() {
            return String.valueOf(fields.get("product_name"));
        }

        public String productVersion() {
            return String.valueOf(fields.get("product_version"));
        }

        public Object latest() {
            return fields.get("is_latest");
        }

        /** The SBOM, as the service behind PIA receives it. */
        public byte[] sbom() {
            return Base64.getDecoder().decode(String.valueOf(fields.get("bom")));
        }

        public String token() {
            return headers.getOrDefault("Authorization", "").replaceFirst("^Bearer ", "");
        }
    }

    /** A request for an identity token. The token is {@code null} if the mock has not given one. */
    public record TokenRequest(
            String method, String address, Map<String, String> headers, String audience, String token) {}

    /** What one test has sent, and the answers that it has replaced. */
    public static final class Part {
        private final List<Upload> uploads = new CopyOnWriteArrayList<>();
        private final AtomicInteger begunUploads = new AtomicInteger();
        private final List<TokenRequest> tokenRequests = new CopyOnWriteArrayList<>();
        private final List<String> otherRequests = new CopyOnWriteArrayList<>();
        private final Queue<MockAnswer> uploadAnswers = new ConcurrentLinkedQueue<>();
        private final Queue<MockAnswer> tokenAnswers = new ConcurrentLinkedQueue<>();
        private volatile MockAnswer everyUploadAnswer;

        private Part() {}

        /** The uploads that have arrived completely. */
        public List<Upload> uploads() {
            return List.copyOf(uploads);
        }

        /** The number of uploads whose headers have arrived. An upload that breaks off counts too. */
        public int begunUploads() {
            return begunUploads.get();
        }

        public List<TokenRequest> tokenRequests() {
            return List.copyOf(tokenRequests);
        }

        /** The requests to every other address. */
        public List<String> otherRequests() {
            return List.copyOf(otherRequests);
        }

        /** Replaces the answers to the next uploads, one after the other. */
        public void answerUploads(MockAnswer... answers) {
            uploadAnswers.addAll(List.of(answers));
        }

        /** Replaces the answers to all uploads for which there is no other one. */
        public void answerEveryUpload(MockAnswer answer) {
            everyUploadAnswer = answer;
        }

        /** Replaces the answers to the next requests for a token, one after the other. */
        public void answerTokenRequests(MockAnswer... answers) {
            tokenAnswers.addAll(List.of(answers));
        }

        /** Forgets everything, before the next build of the same sample. */
        public void reset() {
            uploads.clear();
            begunUploads.set(0);
            tokenRequests.clear();
            otherRequests.clear();
            uploadAnswers.clear();
            everyUploadAnswer = null;
            tokenAnswers.clear();
        }

        private MockAnswer nextUploadAnswer() {
            MockAnswer next = uploadAnswers.poll();
            return next == null ? everyUploadAnswer : next;
        }
    }

    private final Map<String, Part> parts = new ConcurrentHashMap<>();
    private final AtomicLong nextRequestId = new AtomicLong(0x0123456789abcdefL);
    private final ExecutorService threads = Executors.newCachedThreadPool(task -> {
        Thread thread = new Thread(task, "mock-pia");
        thread.setDaemon(true);
        return thread;
    });
    private final Consumer<Supplier<String>> output;
    private final Tls tls;
    private final HttpServer http;
    private final HttpServer https;
    private final MockProxy proxy;
    private final ConnectionCounter forbidden;

    private MockPia(Ports ports, Path folder, Consumer<Supplier<String>> output) throws IOException {
        this.output = output;
        this.tls = Tls.create(folder);
        this.http = listen(HttpServer.create(), ports.http());
        HttpsServer secure = HttpsServer.create();
        secure.setHttpsConfigurator(new HttpsConfigurator(tls.serverContext()));
        this.https = listen(secure, ports.https());
        this.proxy = new MockProxy(ports.proxy(), https.getAddress().getPort());
        this.forbidden = new ConnectionCounter(ports.forbidden());
    }

    /**
     * The mock that all tests of one process share, on these ports and with the files of its certificate in this folder.
     * The first call starts it.
     */
    public static synchronized MockPia shared(Ports ports, Path folder) throws IOException {
        if (shared == null) {
            shared = new MockPia(ports, folder, line -> {});
        }
        return shared;
    }

    /** The mock that all tests of one process share, on free ports. */
    public static MockPia shared() throws IOException {
        return shared(new Ports(0, 0, 0, 0), FOLDER);
    }

    private HttpServer listen(HttpServer server, int port) throws IOException {
        server.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 0);
        server.setExecutor(threads);
        server.createContext("/", this::handle);
        server.start();
        return server;
    }

    public int port() {
        return http.getAddress().getPort();
    }

    /** The port for HTTPS, for a test that needs the server without the proxy. Its certificate names other hosts. */
    public int tlsPort() {
        return https.getAddress().getPort();
    }

    public int proxyPort() {
        return proxy.port();
    }

    /** The base address of a test, for the option {@code endpoint}. */
    public String address(String test) {
        return "http://127.0.0.1:" + port() + (test.isEmpty() ? "" : "/" + test);
    }

    /** The part of the mock that belongs to one test. An address without a path belongs to the empty name. */
    public Part part(String test) {
        return parts.computeIfAbsent(test, name -> new Part());
    }

    /** The certificate of the HTTPS port. */
    public Tls tls() {
        return tls;
    }

    /** The proxy, whose tunnels all end at the HTTPS port. */
    public MockProxy proxy() {
        return proxy;
    }

    /** The port to which the plugin must never connect. The mock names it in {@code polling_url}. */
    public ConnectionCounter forbidden() {
        return forbidden;
    }

    @Override
    public void close() throws IOException {
        http.stop(0);
        https.stop(0);
        proxy.close();
        forbidden.close();
        threads.shutdownNow();
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            String path = exchange.getRequestURI().getRawPath();
            Matcher upload = UPLOAD.matcher(path);
            Matcher token = TOKEN.matcher(path);
            if (upload.matches() && exchange.getRequestMethod().equals("POST")) {
                upload(exchange, part(name(upload)));
            } else if (token.matches()) {
                token(exchange, part(name(token)));
            } else {
                String first = path.startsWith("/v1/") ? "" : path.replaceFirst("^/([^/]*).*", "$1");
                part(first).otherRequests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI());
                exchange.getRequestBody().readAllBytes();
                send(exchange, MockAnswer.of(404, "{\"detail\":\"Not Found\"}"), "");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static String name(Matcher path) {
        return path.group(1) == null ? "" : path.group(1);
    }

    private void upload(HttpExchange exchange, Part part) throws IOException, InterruptedException {
        part.begunUploads.incrementAndGet();
        MockAnswer replaced = part.nextUploadAnswer();
        Map<String, String> headers = headers(exchange);
        String token = headers.getOrDefault("Authorization", "").replaceFirst("^Bearer ", "");
        if (replaced != null && replaced.bytesToRead() < Long.MAX_VALUE) {
            exchange.getRequestBody().readNBytes((int) replaced.bytesToRead());
            send(exchange, replaced, token);
            return;
        }
        Map<String, Object> fields = PiaRules.members(exchange.getRequestBody().readAllBytes());
        PiaRules.Result result = PiaRules.check(headers, fields);
        Upload upload = new Upload(
                exchange.getRequestURI().getRawPath(), headers, fields == null ? Map.of() : fields, result.status());
        part.uploads.add(upload);
        output.accept(() ->
                "Upload of " + upload.productName() + " " + upload.productVersion() + ", SHA-256 " + sha256(upload));
        String followUp = "{\"polling_url\":\"http://127.0.0.1:" + forbidden.port() + "/api/v1/bom/token/0b0c4a5e\"}";
        MockAnswer own = MockAnswer.of(result.status(), result.status() == 200 ? followUp : result.body());
        send(exchange, replaced == null ? own : replaced, token);
    }

    private void token(HttpExchange exchange, Part part) throws IOException, InterruptedException {
        exchange.getRequestBody().readAllBytes();
        Matcher audience = Pattern.compile("(?:^|&)audience=([^&]*)")
                .matcher(String.valueOf(exchange.getRequestURI().getRawQuery()));
        String name = audience.find() ? URLDecoder.decode(audience.group(1), StandardCharsets.UTF_8) : "";
        MockAnswer replaced = part.tokenAnswers.poll();
        String token = replaced == null ? Tokens.token(name) : null;
        part.tokenRequests.add(new TokenRequest(
                exchange.getRequestMethod(), exchange.getRequestURI().toString(), headers(exchange), name, token));
        output.accept(() -> "Request for a token with the audience " + name);
        send(
                exchange,
                replaced == null ? MockAnswer.of(200, "{\"count\":1,\"value\":\"" + token + "\"}") : replaced,
                "");
    }

    /** Sends an answer with the header that PIA adds to each one. */
    private void send(HttpExchange exchange, MockAnswer answer, String token) throws IOException, InterruptedException {
        exchange.getResponseHeaders().set("X-Request-ID", HexFormat.of().toHexDigits(nextRequestId.getAndIncrement()));
        answer.send(exchange, token);
    }

    private static Map<String, String> headers(HttpExchange exchange) {
        Map<String, String> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        exchange.getRequestHeaders().forEach((name, values) -> headers.put(name, String.join(",", values)));
        return headers;
    }

    private static String sha256(Upload upload) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(upload.sbom()));
        } catch (IllegalArgumentException e) {
            return "unknown, because its content is not Base64";
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Lets a person try the plugin, as section 4 of the quickstart describes. */
    public static void main(String[] arguments) throws Exception {
        Ports ports = new Ports(Integer.parseInt(arguments[0]), 0, 0, 0);
        try (MockPia mock = new MockPia(ports, FOLDER, line -> System.out.println(line.get()))) {
            mock.part("refuse").answerEveryUpload(MockAnswer.of(401, "{\"detail\":\"Invalid token\"}"));
            mock.part("fail").answerEveryUpload(MockAnswer.of(502, "{\"detail\":\"Bad Gateway\"}"));
            mock.part("cut").answerEveryUpload(MockAnswer.cutAfterTheRequest());
            System.out.println("The mock listens on " + mock.address("") + ". A throwaway token for one day:");
            System.out.println(Tokens.token(Tokens.KNOWN_WORKLOAD, Instant.now().plus(Duration.ofDays(1)), AUDIENCE));
            Thread.currentThread().join();
        }
    }
}
