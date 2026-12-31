package org.eclipse.csi.pia.samples;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import org.eclipse.csi.pia.mock.MockPia;
import org.eclipse.csi.pia.mock.Tokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.io.TempDir;

/** All samples rely on the checks of their base class. Each test here breaks one rule, as a wrong plugin would do. */
class SampleTest {
    private static final String TOKEN = Tokens.token(MockPia.AUDIENCE);
    private static final String CREDENTIAL = "invented-credential-of-this-test";
    private static final String SBOM_FILE = "target/bom.json";

    private interface Check {
        void check(Sample sample) throws IOException;
    }

    private static final class Checked extends Sample {
        private final Check check;

        private Checked(Check check) {
            this.check = check;
        }

        @Override
        protected void prepare(int build) throws IOException {
            sbom(SBOM_FILE, "my-product", "1.1.0");
        }

        @Override
        protected void check(int build) throws IOException {
            check.check(this);
        }
    }

    private static final Check ONE_UPLOAD = sample -> sample.sent("my-product", "1.1.0", SBOM_FILE);
    private static final Check NO_UPLOAD = sample -> sample.says("Scanning");

    private final HttpClient client =
            HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    private final Map<String, Object> variables = new HashMap<>();
    private Path folder;
    private MockPia mock;

    @BeforeEach
    void playTheInvokerPlugin(@TempDir Path temporary, TestInfo test) throws IOException {
        folder = Files.createDirectory(
                temporary.resolve("sample-" + test.getTestMethod().orElseThrow().getName()));
        Files.writeString(folder.resolve("build.log"), "[INFO] An earlier build, Accepted by PIA\n");
        mock = MockPia.shared();
        variables.put("basedir", folder.toFile());
        variables.put("context", new HashMap<>(Map.of("userProperties", new Properties())));
        variables.put("ports", "0,0,0,0");
        variables.put("target", "target");
        variables.put("token", TOKEN);
        variables.put("credential", CREDENTIAL);
        new Checked(NO_UPLOAD).before(2, variables);
        log("[INFO] Scanning for projects...\n[DEBUG] a detail\nof two lines\n[INFO] BUILD SUCCESS\n");
    }

    private void log(String text) throws IOException {
        Path log = folder.resolve("build.log");
        Files.writeString(log, Files.readString(log) + text);
    }

    private void succeeds(Check check) throws IOException {
        assertTrue(new Checked(check).after(2, variables));
    }

    private void fails(Check check, String problem) {
        AssertionError error = assertThrows(AssertionError.class, () -> new Checked(check).after(2, variables));
        assertEquals(folder.getFileName() + ", build 2:\n  " + problem, error.getMessage());
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(
                        URI.create(mock.address(folder.getFileName().toString()) + path))
                .header("Accept", "application/json")
                .header("User-Agent", "pia-maven-plugin");
    }

    private void upload(HttpRequest.Builder request, String token, String moreFields) throws Exception {
        String sbom = Base64.getEncoder().encodeToString(Files.readAllBytes(folder.resolve(SBOM_FILE)));
        String body = "{\"product_name\":\"my-product\",\"product_version\":\"1.1.0\",\"is_latest\":true,\"bom\":\""
                + sbom + "\"" + moreFields + "}";
        HttpRequest upload = request.header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + token)
                .POST(BodyPublishers.ofString(body))
                .build();
        client.send(upload, BodyHandlers.discarding());
    }

    private void upload() throws Exception {
        upload(request("/v1/upload/sbom"), TOKEN, "");
    }

    private String requestToken() throws Exception {
        HttpRequest request = request("/token?audience=pia.example.org")
                .header("Authorization", "Bearer " + CREDENTIAL)
                .method("GET", BodyPublishers.ofString(""))
                .build();
        String answer = client.send(request, BodyHandlers.ofString()).body();
        return answer.replaceFirst(".*\"value\":\"([^\"]*)\".*", "$1");
    }

    @Test
    void acceptsWhatASampleExpects() throws Exception {
        upload();

        succeeds(ONE_UPLOAD);
    }

    @Test
    void looksOnlyAtTheOutputOfThisBuild() throws IOException {
        succeeds(sample -> {
            sample.says("Scanning", "BUILD SUCCESS");
            sample.saysNot("Accepted by PIA", "a detail", "of two lines");
            sample.saysTimes(1, "[INFO] BUILD");
            sample.saysInOrder("Scanning", "SUCCESS");
            sample.nowhere("Accepted by PIA");
            sample.matches("^\\[INFO\\] BUILD \\w+$");
        });
    }

    @Test
    void noticesWrongTexts() {
        fails(sample -> sample.says("Accepted"), "this text is missing in the messages: Accepted");
        fails(sample -> sample.saysNot("SUCCESS"), "this text must not stand in the messages: SUCCESS");
        fails(sample -> sample.nowhere("a detail"), "this text must not stand in the output: a detail");
        fails(sample -> sample.saysTimes(1, "[INFO]"), "this text stands 2 times in the messages instead of 1: [INFO]");
        fails(
                sample -> sample.saysInOrder("SUCCESS", "Scanning"),
                "this text is missing or stands at another place in the messages: Scanning");
        fails(sample -> sample.matches("^BUILD"), "nothing in the messages matches ^BUILD");
        fails(sample -> {}, "the sample checks nothing after this build");
    }

    @Test
    void readsNoTraceOfAnException() throws IOException {
        log("[ERROR] Message\norg.example.AnyException: Message\n    at org.example.Any\n[ERROR] End\n");

        succeeds(sample -> sample.saysTimes(1, "Message"));
    }

    @Test
    void noticesAnUploadTooManyOrTooFew() throws Exception {
        fails(ONE_UPLOAD, "this upload has not arrived: \"my-product\" \"1.1.0\" true with target/bom.json");
        upload();
        fails(
                NO_UPLOAD,
                "an upload that the sample does not expect: \"my-product\" \"1.1.0\"\n"
                        + "  1 uploads have begun instead of 0");
    }

    @Test
    void noticesAnUploadWithAnotherContent() throws Exception {
        upload();
        int size = (int) Files.size(folder.resolve(SBOM_FILE));

        fails(
                sample -> sample.sent("my-product", "1.1.0", false, SBOM_FILE),
                "upload 1 contains \"my-product\" \"1.1.0\" true and " + size
                        + " bytes instead of \"my-product\" \"1.1.0\" false with target/bom.json");
        Files.writeString(folder.resolve("other.json"), "{}");
        fails(
                sample -> sample.sent("my-product", "1.1.0", "other.json"),
                "upload 1 contains \"my-product\" \"1.1.0\" true and " + size
                        + " bytes instead of \"my-product\" \"1.1.0\" true with other.json");
    }

    @Test
    void noticesARequestThatIsNotTheOneOfTheContract() throws Exception {
        upload(request("/v1/upload/sbom").header("X-Build", "1"), TOKEN, ",\"build\":1");

        fails(
                ONE_UPLOAD,
                "an upload has other headers than those of the contract: "
                        + "[accept, authorization, content-length, content-type, host, user-agent, x-build]\n"
                        + "  an upload is not the one of the contract: application/json "
                        + "[product_name, product_version, is_latest, bom, build]");
    }

    @Test
    void noticesATokenThatWasNotObtainedForTheUpload() throws Exception {
        String first = requestToken();
        String second = requestToken();
        upload(request("/v1/upload/sbom"), first, "");
        upload(request("/v1/upload/sbom"), first, "");

        fails(
                sample -> {
                    sample.tokenRequests(2);
                    sample.sent("my-product", "1.1.0", SBOM_FILE);
                    sample.sent("my-product", "1.1.0", SBOM_FILE);
                },
                "an upload does not contain the token that was obtained for it");
        assertTrue(second.length() > 100);
    }

    @Test
    void noticesARequestForAToken() throws Exception {
        requestToken();

        fails(NO_UPLOAD, "1 requests for a token instead of 0");
    }

    @Test
    void noticesARequestToAnotherAddress() throws Exception {
        client.send(request("/v2").GET().build(), BodyHandlers.discarding());

        fails(NO_UPLOAD, "requests to another address: [GET /" + folder.getFileName() + "/v2]");
    }

    @Test
    void noticesAConnectionToTheForbiddenPort() throws Exception {
        int before = mock.forbidden().connections();
        new Socket("127.0.0.1", mock.forbidden().port()).close();
        while (mock.forbidden().connections() == before) {
            Thread.sleep(5);
        }

        fails(NO_UPLOAD, "1 connections to the port that nobody may use");
    }

    @Test
    void noticesARequestAtTheProxy() throws Exception {
        try (Socket socket = new Socket("127.0.0.1", mock.proxyPort())) {
            String host = folder.getFileName() + ".pia.example.org:443";
            socket.getOutputStream()
                    .write(("CONNECT " + host + " HTTP/1.1\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            assertEquals('H', socket.getInputStream().read());

            fails(NO_UPLOAD, "requests at the proxy: [" + host + "] instead of []");
        }
    }

    @Test
    void noticesACommandInTheOutput() throws IOException {
        log("[INFO] ::error title=x::y \u001b[31m\n");

        fails(
                NO_UPLOAD,
                "a control character or a command in the output: ESC\n"
                        + "  a control character or a command in the output: ::error");
    }

    @Test
    void noticesASecretInTheOutputAndInAFile() throws Exception {
        String token = requestToken();
        log("[DEBUG] " + TOKEN + "\n[INFO] " + CREDENTIAL + "\n");
        Files.writeString(folder.resolve("target/report.txt"), token);

        fails(
                sample -> sample.tokenRequests(1),
                "a secret in line 5 of the output\n  a secret in line 6 of the output\n"
                        + "  a secret in target/report.txt");
    }

    @Test
    void noticesAChangeOfAFileWithASecret() throws IOException {
        Sample preparing = new Sample() {
            @Override
            protected void prepare(int build) throws IOException {
                secretFile("token.jwt", TOKEN + "\n", TOKEN);
            }

            @Override
            protected void check(int build) {}
        };
        preparing.before(2, variables);
        log("[INFO] Scanning for projects...\n");
        succeeds(NO_UPLOAD);

        Files.writeString(folder.resolve("token.jwt"), TOKEN);
        fails(NO_UPLOAD, "a build has changed token.jwt");
    }
}
