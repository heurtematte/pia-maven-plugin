package org.eclipse.csi.pia.mock;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.net.Socket;
import java.net.SocketException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The mock has to behave as contracts/pia-sbom-upload.md says. Every other test relies on it. */
class MockPiaTest {
    private static final byte[] SBOM = "{\"bomFormat\":\"CycloneDX\"}".getBytes(StandardCharsets.UTF_8);
    private static final String BOM = Base64.getEncoder().encodeToString(SBOM);

    private final HttpClient client =
            HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    private MockPia mock;
    private String address;
    private MockPia.Part part;

    @BeforeEach
    void startMock(TestInfo test) throws IOException {
        mock = MockPia.shared();
        String name = "mock-" + test.getTestMethod().orElseThrow().getName();
        address = mock.address(name);
        part = mock.part(name);
        part.reset();
    }

    @Test
    void acceptsTheRequestOfTheContract() throws Exception {
        String token = Tokens.token(MockPia.AUDIENCE);

        HttpResponse<String> answer = upload(body("my-product", "1.1.0"), "Bearer " + token);

        assertEquals(200, answer.statusCode());
        assertEquals(
                "{\"polling_url\":\"http://127.0.0.1:" + mock.forbidden().port() + "/api/v1/bom/token/0b0c4a5e\"}",
                answer.body());
        assertTrue(answer.headers().firstValue("X-Request-ID").orElseThrow().matches("[0-9a-f]{16}"));
        MockPia.Upload upload = part.uploads().get(0);
        assertEquals("my-product", upload.productName());
        assertEquals("1.1.0", upload.productVersion());
        assertEquals(true, upload.latest());
        assertArrayEquals(SBOM, upload.sbom());
        assertEquals(token, upload.token());
        assertEquals(200, upload.status());
        assertEquals(
                Set.of("product_name", "product_version", "is_latest", "bom"),
                upload.fields().keySet());
        assertEquals("application/json", upload.headers().get("content-type"));
    }

    @Test
    void acceptsATokenWithSeveralAudiences() throws Exception {
        String token = Tokens.token("another.example.org", MockPia.AUDIENCE);

        assertEquals(200, upload(body("my-product", "1.1.0"), "Bearer " + token).statusCode());
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            quoteCharacter = '\0',
            value = {
                "\"product_version\":\"1\",\"bom\":\"x\"                                     | 422 | product_name",
                "\"product_name\":\"\",\"product_version\":\"1\",\"bom\":\"x\"               | 422 | product_name",
                "\"product_name\":7,\"product_version\":\"1\",\"bom\":\"x\"                  | 422 | product_name",
                "\"product_name\":null,\"product_version\":\"1\",\"bom\":\"x\"               | 422 | product_name",
                "\"product_name\":\"a\\u202eb\",\"product_version\":\"1\",\"bom\":\"x\"      | 422 | product_name",
                "\"product_name\":\"a\\u00a0b\",\"product_version\":\"1\",\"bom\":\"x\"      | 422 | product_name",
                "\"product_name\":\"a\",\"product_version\":\"1\\n\",\"bom\":\"x\"           | 422 | product_version",
                "\"product_name\":\"a\",\"product_version\":true,\"bom\":\"x\"               | 422 | product_version",
                "\"product_name\":\"a\",\"product_version\":\"1\"                            | 422 | bom",
                "\"product_name\":\"a\",\"product_version\":\"1\",\"bom\":{}                 | 422 | bom",
                "\"product_name\":\"a\",\"product_version\":\"1\",\"bom\":\"x\",\"is_latest\":\"true\" | 422 | is_latest",
                "\"product_name\":\"a\",\"product_version\":\"1\",\"bom\":\"x\",\"is_latest\":1        | 422 | is_latest",
                "\"product_name\":\"a b\",\"product_version\":\"1\",\"bom\":\"not Base64!\"  | 200 | polling_url",
                "\"product_name\":\"a\",\"product_version\":\"1\",\"bom\":\"x\",\"is_latest\":false    | 200 | polling_url",
                "\"product_name\":\"a\",\"product_version\":\"1\",\"bom\":\"x\",\"is_lastest\":false   | 200 | polling_url",
                "\"product_name\":\"unregistered\",\"product_version\":\"1\",\"bom\":\"x\"   | 401 | No product"
            })
    void checksEveryField(String members, int status, String named) throws Exception {
        HttpResponse<String> answer = upload("{" + members + "}", bearer());

        assertEquals(status, answer.statusCode());
        assertTrue(answer.body().contains(named), answer.body());
    }

    @Test
    void checksInTheOrderOfPia() throws Exception {
        String wrongName = body("", "1.1.0");

        assertEquals("json_invalid", problem(upload("no JSON", null)));
        assertEquals("missing authorization", problem(upload(body("my-product", "1.1.0"), null)));
        assertEquals("missing authorization and product_name", problem(upload(wrongName, null)));
        assertEquals("401", problem(upload(wrongName, "bearer " + Tokens.token(MockPia.AUDIENCE))));
        assertEquals("401", problem(upload(wrongName, "Bearer abc")));
        assertEquals("product_name", problem(upload(wrongName, bearer())));
        assertEquals("401", problem(upload(body("unregistered", "1.1.0"), bearer())));
    }

    /** The first thing that an answer complains about, in a few words. */
    private static String problem(HttpResponse<String> answer) {
        String body = answer.body();
        if (answer.statusCode() == 401) {
            return "401";
        }
        if (body.contains("json_invalid")) {
            return "json_invalid";
        }
        boolean header = body.contains("\"header\",\"authorization\"");
        boolean field = body.contains("\"body\",\"product_name\"");
        return header ? "missing authorization" + (field ? " and product_name" : "") : field ? "product_name" : body;
    }

    @Test
    void refusesEveryOtherToken() throws Exception {
        Instant later = Instant.now().plusSeconds(60);
        List<String> tokens = List.of(
                "not-a-token",
                "a.b.c",
                Tokens.token("another.example.org"),
                Tokens.token(Tokens.KNOWN_WORKLOAD, Instant.now().minusSeconds(1), MockPia.AUDIENCE),
                Tokens.token("unknown", later, MockPia.AUDIENCE));

        for (String token : tokens) {
            HttpResponse<String> answer = upload(body("my-product", "1.1.0"), "Bearer " + token);
            assertEquals(401, answer.statusCode());
            assertTrue(answer.body().matches("\\{\"detail\":\"[^\"]+\"}"), answer.body());
            assertFalse(answer.headers().firstValue("WWW-Authenticate").isPresent());
        }
    }

    @Test
    void needsAJsonType() throws Exception {
        HttpRequest request = request("/v1/upload/sbom")
                .header("Authorization", bearer())
                .POST(BodyPublishers.ofString(body("my-product", "1.1.0")))
                .build();

        assertEquals(422, client.send(request, BodyHandlers.ofString()).statusCode());
    }

    @Test
    void answersEveryOtherAddressWith404() throws Exception {
        HttpResponse<String> answer =
                client.send(request("/v2/upload/sbom").GET().build(), BodyHandlers.ofString());

        assertEquals(404, answer.statusCode());
        assertEquals("{\"detail\":\"Not Found\"}", answer.body());
        assertEquals(1, part.otherRequests().size());
        assertTrue(part.otherRequests().get(0).startsWith("GET /mock-"));
        assertEquals(0, part.begunUploads());
    }

    @Test
    void replacesTheNextAnswers() throws Exception {
        part.answerUploads(
                MockAnswer.of(502, "{\"detail\":\"Bad Gateway\"}"),
                MockAnswer.of(200, "<html>").header("Content-Type", "text/html").header("X-Request-ID", null),
                MockAnswer.redirect(307, "https://other.example.org/"),
                MockAnswer.quoting(400, token -> "bad header " + token));
        String token = Tokens.token(MockPia.AUDIENCE);

        HttpResponse<String> first = upload(body("a", "1"), "Bearer " + token);
        HttpResponse<String> second = upload(body("a", "1"), "Bearer " + token);
        HttpResponse<String> third = upload(body("a", "1"), "Bearer " + token);
        HttpResponse<String> fourth = upload(body("a", "1"), "Bearer " + token);
        HttpResponse<String> fifth = upload(body("a", "1"), "Bearer " + token);

        assertEquals("502 {\"detail\":\"Bad Gateway\"}", first.statusCode() + " " + first.body());
        assertTrue(first.headers().firstValue("X-Request-ID").isPresent());
        assertEquals("200 <html>", second.statusCode() + " " + second.body());
        assertEquals("text/html", second.headers().firstValue("Content-Type").orElseThrow());
        assertFalse(second.headers().firstValue("X-Request-ID").isPresent());
        assertEquals(307, third.statusCode());
        assertEquals(
                "https://other.example.org/",
                third.headers().firstValue("Location").orElseThrow());
        assertEquals("bad header " + token, fourth.body());
        assertEquals(200, fifth.statusCode());
        assertTrue(fifth.body().contains("polling_url"));
        assertEquals(5, part.uploads().size());
    }

    @Test
    void replacesEveryAnswer() throws Exception {
        part.answerEveryUpload(MockAnswer.of(503, ""));

        assertEquals(503, upload(body("a", "1"), bearer()).statusCode());
        assertEquals(503, upload(body("a", "1"), bearer()).statusCode());
    }

    @Test
    void waitsBeforeAnAnswerAndInsideOfIt() throws Exception {
        part.answerUploads(
                MockAnswer.of(200, "{}").after(Duration.ofMillis(300)),
                MockAnswer.slowly(200, "{}", Duration.ofMillis(150)));

        for (int i = 0; i < 2; i++) {
            long start = System.nanoTime();
            assertEquals("{}", upload(body("a", "1"), bearer()).body());
            assertTrue(System.nanoTime() - start >= Duration.ofMillis(300).toNanos());
        }
    }

    /** An upload that breaks off counts too, so that a test notices it. */
    @ParameterizedTest
    @ValueSource(longs = {0, 10})
    void cutsTheConnectionInsideOfTheRequest(long bytes) throws Exception {
        part.answerUploads(MockAnswer.cutAfter(bytes));

        assertEquals("", uploadOnce(body("a", "1").replace(BOM, "A".repeat(10_000_000))));
        assertEquals(1, part.begunUploads());
        assertEquals(List.of(), part.uploads());
    }

    @Test
    void cutsTheConnectionAfterTheRequestAndInsideOfTheAnswer() throws Exception {
        part.answerUploads(MockAnswer.cutAfterTheRequest(), MockAnswer.cutInside(200, "{\"polling_url\":\"\"}"));

        assertEquals("", uploadOnce(body("a", "1")));
        assertTrue(uploadOnce(body("a", "1")).endsWith("\r\n\r\n{\"polling"));
        assertEquals(2, part.begunUploads());
        assertEquals(2, part.uploads().size());
    }

    /** Uploads without the HTTP client of the JDK, which can repeat a request by itself: research.md, R13. */
    private String uploadOnce(String body) throws IOException {
        String path = URI.create(address).getPath() + "/v1/upload/sbom";
        try (Socket socket = new Socket("127.0.0.1", mock.port())) {
            try {
                socket.getOutputStream()
                        .write(("POST " + path + " HTTP/1.1\r\nHost: 127.0.0.1\r\nContent-Type: application/json\r\n"
                                        + "Content-Length: " + body.length() + "\r\n\r\n" + body)
                                .getBytes(StandardCharsets.US_ASCII));
                return new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            } catch (SocketException e) {
                return "";
            }
        }
    }

    @Test
    void sendsAnEndlessAnswer() throws Exception {
        part.answerUploads(MockAnswer.endless(200));
        HttpRequest request = request("/v1/upload/sbom")
                .POST(BodyPublishers.ofString(body("a", "1")))
                .build();

        try (InputStream answer =
                client.send(request, BodyHandlers.ofInputStream()).body()) {
            assertEquals(1_000_000, answer.readNBytes(1_000_000).length);
        }
    }

    @Test
    void keepsTheTestsApart() throws Exception {
        upload(body("a", "1"), bearer());

        assertEquals(1, part.uploads().size());
        assertEquals(List.of(), mock.part("mock-another-test").uploads());
        part.reset();
        assertEquals(List.of(), part.uploads());
        assertEquals(0, part.begunUploads());
    }

    /** An installation can be served below a path of its own, or directly below the host. */
    @Test
    void servesAnyBaseAddress() throws Exception {
        for (String base : List.of("/below/a/path", "/")) {
            URI uri = URI.create((base.equals("/") ? mock.address("") : address + base) + "/v1/upload/sbom");
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .header("Authorization", bearer())
                    .header("Content-Type", "application/json")
                    .POST(BodyPublishers.ofString(body("a", "1")))
                    .build();
            assertEquals(200, client.send(request, BodyHandlers.ofString()).statusCode());
        }
        assertEquals(1, part.uploads().size());
        assertTrue(part.uploads().get(0).path().endsWith("/below/a/path/v1/upload/sbom"));
        assertEquals(1, mock.part("").uploads().size());
        mock.part("").reset();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/token?api-version=2.0&", "//token?", "/token?"})
    void suppliesATokenForTheRequestedAudience(String form) throws Exception {
        HttpRequest request = request(form + "audience=urn%3Aexample%3Apia%2Ba")
                .header("Authorization", "Bearer throwaway-credential")
                .GET()
                .build();

        HttpResponse<String> answer = client.send(request, BodyHandlers.ofString());

        MockPia.TokenRequest received = part.tokenRequests().get(0);
        assertEquals("GET", received.method());
        assertTrue(received.address().endsWith(form + "audience=urn%3Aexample%3Apia%2Ba"));
        assertEquals("urn:example:pia+a", received.audience());
        assertEquals("Bearer throwaway-credential", received.headers().get("authorization"));
        assertEquals(200, answer.statusCode());
        assertTrue(answer.body().contains("\"value\":\"" + received.token() + "\""));
        String claims =
                new String(Base64.getUrlDecoder().decode(received.token().split("\\.")[1]), StandardCharsets.UTF_8);
        assertTrue(claims.contains("\"aud\":\"urn:example:pia+a\""), claims);
    }

    @Test
    void givesANewTokenForEachRequestAndReplacesAnswers() throws Exception {
        part.answerTokenRequests(MockAnswer.of(503, ""));
        HttpRequest request =
                request("/token?audience=" + MockPia.AUDIENCE).GET().build();

        assertEquals(503, client.send(request, BodyHandlers.ofString()).statusCode());
        client.send(request, BodyHandlers.ofString());
        client.send(request, BodyHandlers.ofString());

        List<MockPia.TokenRequest> received = part.tokenRequests();
        assertEquals(3, received.size());
        assertEquals(null, received.get(0).token());
        assertNotEquals(received.get(1).token(), received.get(2).token());
        assertEquals(0, part.begunUploads());
    }

    @Test
    void countsAConnectionWithoutARequest() throws Exception {
        try (ConnectionCounter counter = new ConnectionCounter(0)) {
            for (int i = 1; i <= 3; i++) {
                new Socket("127.0.0.1", counter.port()).close();
                Instant limit = Instant.now().plusSeconds(10);
                while (counter.connections() < i && Instant.now().isBefore(limit)) {
                    Thread.sleep(5);
                }
                assertEquals(i, counter.connections());
            }
        }
    }

    private static String body(String name, String version) {
        return "{\"product_name\":\"" + name + "\",\"product_version\":\"" + version
                + "\",\"is_latest\":true,\"bom\":\"" + BOM + "\"}";
    }

    private static String bearer() {
        return "Bearer " + Tokens.token(MockPia.AUDIENCE);
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(address + path)).timeout(Duration.ofSeconds(20));
    }

    private HttpResponse<String> upload(String body, String authorization) throws IOException, InterruptedException {
        HttpRequest.Builder request = request("/v1/upload/sbom").header("Content-Type", "application/json");
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        return client.send(request.POST(BodyPublishers.ofString(body)).build(), BodyHandlers.ofString());
    }
}
