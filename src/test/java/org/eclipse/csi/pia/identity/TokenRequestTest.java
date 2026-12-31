package org.eclipse.csi.pia.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.eclipse.csi.pia.identity.TokenFailure.Reason;
import org.eclipse.csi.pia.mock.MockAnswer;
import org.eclipse.csi.pia.mock.MockPia;
import org.eclipse.csi.pia.mock.MockProxy;
import org.eclipse.csi.pia.mock.Tokens;
import org.eclipse.csi.pia.transport.ProxySetting;
import org.eclipse.csi.pia.transport.Transport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** contracts/identity-token.md, "Requesting a token"; 001, FR-003, FR-014 and FR-015. */
class TokenRequestTest {
    private static final String AUDIENCE = "pia.example.org";
    private static final String CREDENTIAL = "credential-7f3a91c4";

    private MockPia mock;
    private String name;

    @BeforeEach
    void prepare(TestInfo test) throws IOException {
        mock = MockPia.shared();
        name = "request-" + test.getTestMethod().orElseThrow().getName().toLowerCase(Locale.ROOT);
    }

    private static IdentityToken obtain(String address, String audience) throws TokenFailure {
        return obtain(address, audience, CREDENTIAL, null);
    }

    private static IdentityToken obtain(String address, String audience, String credential, ProxySetting proxy)
            throws TokenFailure {
        Transport transport =
                new Transport(Duration.ofSeconds(20), Duration.ofSeconds(5), any -> Optional.ofNullable(proxy));
        Map<String, String> environment =
                Map.of("ACTIONS_ID_TOKEN_REQUEST_URL", address, "ACTIONS_ID_TOKEN_REQUEST_TOKEN", credential);
        return TokenSource.choose(Optional.empty(), environment, Path.of(""), transport, true)
                .obtain(audience);
    }

    private static TokenFailure failure(String address) {
        return clean(assertThrows(TokenFailure.class, () -> obtain(address, AUDIENCE)));
    }

    private static TokenFailure clean(TokenFailure failure) {
        assertFalse(failure.getMessage().contains("7f3a91c4"), failure.getMessage());
        assertNull(failure.getCause());
        return failure;
    }

    @Test
    void sendsTheRequestOfTheContract() throws TokenFailure {
        IdentityToken token = obtain(mock.address(name) + "/token", AUDIENCE);

        MockPia.TokenRequest request = mock.part(name).tokenRequests().get(0);
        assertEquals(request.token(), token.value());
        assertEquals("the token service 127.0.0.1", token.source());
        assertEquals("GET", request.method());
        assertEquals("/" + name + "/token?audience=pia.example.org", request.address());
        assertEquals(
                Map.of(
                        "Accept", "application/json",
                        "Authorization", "Bearer " + CREDENTIAL,
                        "Content-Length", "0",
                        "Host", "127.0.0.1:" + mock.port(),
                        "User-Agent", "pia-maven-plugin"),
                Map.copyOf(request.headers()).entrySet().stream()
                        .collect(Collectors.toMap(entry -> canonical(entry.getKey()), Map.Entry::getValue)));
    }

    /** The server of the JDK writes only the first letter of a header in upper case. */
    private static String canonical(String header) {
        return Stream.of(header.split("-"))
                .map(word -> word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1))
                .collect(Collectors.joining("-"));
    }

    /** research.md, R20: the platforms give their address in different forms. */
    @ParameterizedTest
    @CsvSource({
        "//idtoken/7/token,          //idtoken/7/token?audience=pia.example.org",
        "/token?api-version=2.0&a=%C3%A9, /token?api-version=2.0&a=%C3%A9&audience=pia.example.org",
        "/token?,                    /token?&audience=pia.example.org"
    })
    void leavesTheAddressAsItIs(String address, String requested) throws TokenFailure {
        obtain(mock.address(name) + address, AUDIENCE);

        List<MockPia.TokenRequest> requests = mock.part(name).tokenRequests();
        assertEquals("/" + name + requested, requests.get(requests.size() - 1).address());
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://pia.example.org/a?b=c&d#e", "a b+c%20d", "bücher.example", "'quoted'", "a=b"})
    void encodesTheAudience(String audience) throws TokenFailure {
        assertEquals(
                List.of(audience),
                obtain(mock.address(name) + "/token", audience).audiences());

        List<MockPia.TokenRequest> requests = mock.part(name).tokenRequests();
        assertEquals(audience, requests.get(requests.size() - 1).audience());
        assertFalse(requests.get(requests.size() - 1).address().contains("+"));
    }

    @ParameterizedTest
    @CsvSource({
        "http://token.example.org/token,           'it has to begin with https://, because the token must not be sent without encryption'",
        "https://user:7f3a91c4@token.example.org/, 'it contains a user name or a password, which must not be there'",
        "https://token.example.org/token#part,     it contains a fragment",
        "not an address,                           it is not a valid address"
    })
    void refusesAnAddressThatCannotBeUsed(String address, String problem) {
        TokenFailure failure = failure(address);

        assertEquals(Reason.SERVICE_ADDRESS, failure.reason());
        assertEquals("the variable ACTIONS_ID_TOKEN_REQUEST_URL", failure.source());
        assertEquals(problem, failure.detail());
    }

    @ParameterizedTest
    @ValueSource(strings = {"7f3a91c4\n", "7f3a91c4\r\nX-Other: a", "7f3a91c4\u0000", "7f3a91c4é", "\u007F"})
    void refusesACredentialThatNoHeaderCanHave(String credential) {
        String address = mock.address(name) + "/token";

        TokenFailure failure =
                clean(assertThrows(TokenFailure.class, () -> obtain(address, AUDIENCE, credential, null)));

        assertEquals(Reason.CREDENTIAL, failure.reason());
        assertEquals(0, mock.part(name).tokenRequests().size());
    }

    /** Each pause is a real one, so all cases run at the same time. */
    @Test
    void repeatsWhatCanHelp() throws Exception {
        Map<String, MockAnswer> once = new LinkedHashMap<>();
        for (int status : new int[] {429, 500, 502, 503, 504}) {
            // Retry-After is ignored: a value of one hour would otherwise hold the build.
            once.put("status-" + status, MockAnswer.of(status, CREDENTIAL).header("Retry-After", "3600"));
        }
        once.put("lost", MockAnswer.cutAfterTheRequest());
        once.put("cut", MockAnswer.cutInside(200, "{\"value\":\"" + Tokens.token(AUDIENCE) + "\"}"));
        once.put("late", MockAnswer.of(200, "{}").after(Duration.ofSeconds(8)));
        List<CompletableFuture<Void>> cases = new ArrayList<>();
        once.forEach((label, answer) -> {
            MockPia.Part part = mock.part(name + "-" + label);
            part.answerTokenRequests(answer);
            cases.add(run(() -> {
                String value = obtain(mock.address(name + "-" + label) + "/token", AUDIENCE)
                        .value();
                assertEquals(2, part.tokenRequests().size(), label);
                assertEquals(part.tokenRequests().get(1).token(), value);
            }));
        });
        MockAnswer busy = MockAnswer.of(503, CREDENTIAL);
        MockPia.Part always = mock.part(name + "-always");
        always.answerTokenRequests(busy, busy, busy);
        cases.add(run(() -> {
            TokenFailure failure = failure(mock.address(name + "-always") + "/token");
            assertEquals(Reason.SERVICE_FAILED, failure.reason());
            assertEquals("status 503 after 3 attempts", failure.detail());
            assertEquals(3, always.tokenRequests().size());
        }));
        MockPia.Part lost = mock.part(name + "-always-lost");
        lost.answerTokenRequests(
                MockAnswer.cutAfterTheRequest(), MockAnswer.cutAfterTheRequest(), MockAnswer.cutAfterTheRequest());
        cases.add(run(() -> {
            TokenFailure failure = failure(mock.address(name + "-always-lost") + "/token");
            assertEquals("no complete answer after 3 attempts", failure.detail());
            // The JDK repeats a lost request by itself, unless the plugin prevents it.
            assertEquals(3, lost.tokenRequests().size());
        }));
        cases.add(run(() -> {
            TokenFailure failure = failure("http://127.0.0.1:" + unusedPort() + "/token");
            assertEquals(Reason.SERVICE_FAILED, failure.reason());
            assertEquals("no connection after 3 attempts", failure.detail());
            assertEquals("the token service 127.0.0.1", failure.source());
        }));
        for (CompletableFuture<Void> one : cases) {
            one.get();
        }
    }

    private interface Case {
        void run() throws Exception;
    }

    private static CompletableFuture<Void> run(Case one) {
        CompletableFuture<Void> result = new CompletableFuture<>();
        new Thread(() -> {
                    try {
                        one.run();
                        result.complete(null);
                    } catch (Exception | AssertionError e) {
                        result.completeExceptionally(e);
                    }
                })
                .start();
        return result;
    }

    private static int unusedPort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    @ParameterizedTest
    @CsvSource({
        "201, NO_TOKEN_IN_ANSWER",
        "204, NO_TOKEN_IN_ANSWER",
        "301, REDIRECT",
        "302, REDIRECT",
        "307, REDIRECT",
        "400, NO_TOKEN_IN_ANSWER",
        "401, REFUSED",
        "403, REFUSED",
        "404, NO_TOKEN_IN_ANSWER",
        "407, NO_TOKEN_IN_ANSWER",
        "501, NO_TOKEN_IN_ANSWER"
    })
    void doesNotRepeatAnyOtherStatus(int status, Reason reason) {
        MockPia.Part part = mock.part(name + status);
        String body = status == 204 ? "" : "{\"value\":\"" + CREDENTIAL + "\"}";
        part.answerTokenRequests(
                MockAnswer.of(status, body).header("Location", mock.address(name + status) + "/other"));

        TokenFailure failure = failure(mock.address(name + status) + "/token");

        assertEquals(reason, failure.reason());
        assertEquals("status " + status, failure.detail());
        assertEquals(1, part.tokenRequests().size());
        assertEquals(List.of(), part.otherRequests());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "credential-7f3a91c4",
                "{}",
                "[]",
                "{\"value\":null}",
                "{\"value\":\"\"}",
                "{\"value\":\" \"}",
                "{\"value\":7}",
                "{\"Value\":\"credential-7f3a91c4\"}",
                "{\"value\":\"credential-7f3a91c4\",\"value\":\"b\"}",
                "{\"value\":\"credential-7f3a91c4\"}}"
            })
    void refusesAnAnswerWithoutAToken(String body) {
        MockPia.Part part = mock.part(name);
        part.reset();
        part.answerTokenRequests(MockAnswer.of(200, body));

        TokenFailure failure = failure(mock.address(name) + "/token");

        assertEquals(Reason.NO_TOKEN_IN_ANSWER, failure.reason());
        assertEquals("status 200", failure.detail());
        assertEquals(1, part.tokenRequests().size());
    }

    @Test
    void refusesAnAnswerThatIsTooLongOrGivesAWrongToken() {
        MockPia.Part part = mock.part(name);
        part.answerTokenRequests(
                MockAnswer.of(200, "{\"value\":\"" + Tokens.token(AUDIENCE) + "\"}" + " ".repeat(65_536)),
                MockAnswer.of(200, "{\"value\":\"" + Tokens.token("other") + "\"}"),
                MockAnswer.of(200, "{\"value\":\"" + CREDENTIAL + "\"}"));

        assertEquals(
                Reason.NO_TOKEN_IN_ANSWER,
                failure(mock.address(name) + "/token").reason());
        TokenFailure other = failure(mock.address(name) + "/token");
        assertEquals(Reason.OTHER_AUDIENCE, other.reason());
        assertEquals("the token service 127.0.0.1", other.source());
        assertEquals(Reason.PARTS, failure(mock.address(name) + "/token").reason());
        assertEquals(3, part.tokenRequests().size());
    }

    /** The mock has a certificate that nobody trusts here, and the proxy leads to it. */
    @Test
    void doesNotRepeatWhatCannotHelp() {
        String host = name + ".pia.example.org";
        ProxySetting proxy = new ProxySetting("127.0.0.1", mock.proxyPort(), "", "");
        MockProxy.Host tunnel = mock.proxy().host(name);

        TokenFailure notVerified = clean(assertThrows(
                TokenFailure.class,
                () -> obtain("https://" + host + "/" + name + "/token", AUDIENCE, CREDENTIAL, proxy)));
        assertEquals(Reason.SERVICE_NOT_VERIFIED, notVerified.reason());
        assertEquals("the token service " + host, notVerified.source());
        assertEquals(1, tunnel.requests().size());

        tunnel.reset();
        tunnel.requireLogin("user:password");
        TokenFailure login = clean(assertThrows(
                TokenFailure.class,
                () -> obtain("https://" + host + "/" + name + "/token", AUDIENCE, CREDENTIAL, proxy)));
        assertEquals(Reason.PROXY_LOGIN, login.reason());
        assertEquals(1, tunnel.requests().size());
        assertEquals(0, mock.part(name).tokenRequests().size());
    }

    @Test
    void stopsWhenMavenIsInterrupted() throws Exception {
        mock.part(name).answerTokenRequests(MockAnswer.of(503, ""));
        CompletableFuture<Reason> reason = new CompletableFuture<>();
        Thread maven = new Thread(
                () -> reason.complete(failure(mock.address(name) + "/token").reason()));
        maven.start();
        Thread.sleep(1000);
        maven.interrupt();

        assertEquals(Reason.INTERRUPTED, reason.get());
        assertEquals(1, mock.part(name).tokenRequests().size());
    }
}
