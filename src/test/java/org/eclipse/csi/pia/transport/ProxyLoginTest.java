package org.eclipse.csi.pia.transport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest.BodyPublishers;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.eclipse.csi.pia.mock.MockAnswer;
import org.eclipse.csi.pia.mock.MockPia;
import org.eclipse.csi.pia.mock.MockProxy;
import org.eclipse.csi.pia.transport.Answer.Failure;
import org.eclipse.csi.pia.transport.ProxyRefusal.Reason;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** research.md, R16, and contracts/pia-sbom-upload.md, "How the plugin reads the answer". */
class ProxyLoginTest {
    private static final String PROPERTY = "jdk.http.auth.tunneling.disabledSchemes";
    private static final String TOKEN = "header7f3a91c4.payload7f3a91c4.signature7f3a91c4";
    private static final Duration LONG = Duration.ofSeconds(20);

    private MockPia mock;
    private MockPia.Part part;
    private MockProxy.Host host;
    private URI address;

    /** Surefire sets the property to nothing. The JDK reads it with the first body, and never again. */
    @BeforeEach
    void prepare(TestInfo test) throws IOException {
        BodyPublishers.ofString("");
        mock = MockPia.shared();
        String label = "login-" + test.getTestMethod().orElseThrow().getName().toLowerCase(Locale.ROOT);
        part = mock.part(label);
        part.reset();
        host = mock.proxy().host(label);
        host.reset();
        address = URI.create("https://" + label + ".pia.example.org/" + label + "/v1/upload/sbom");
    }

    @AfterEach
    void restoreTheProperty() {
        System.setProperty(PROPERTY, "");
    }

    private static void property(String value) {
        if (value == null) {
            System.clearProperty(PROPERTY);
        } else {
            System.setProperty(PROPERTY, value);
        }
    }

    private Attempts call(String user, String password, Duration connection, AtomicInteger bodies) throws Exception {
        ProxySetting proxy = new ProxySetting("127.0.0.1", mock.proxyPort(), user, password);
        return mock.tls()
                .whileTrusted(() -> new Transport(connection, LONG, any -> Optional.of(proxy))
                        .post(
                                address,
                                Map.of("Authorization", "Bearer " + TOKEN),
                                () -> {
                                    bodies.incrementAndGet();
                                    return BodyPublishers.ofString("{}");
                                },
                                answer -> answer.failure() != Failure.NONE));
    }

    private Attempts call(String user, String password) throws Exception {
        return call(user, password, LONG, new AtomicInteger());
    }

    /** The user or the password, which the proxy sees only in the header for its login. */
    private long logins() {
        return host.requests().stream()
                .filter(request -> request.contains("\r\nProxy-Authorization: Basic "))
                .count();
    }

    private void checkRequests(int number, int logins) {
        assertEquals(number, host.requests().size());
        assertEquals(logins, logins());
        host.requests().forEach(request -> {
            assertTrue(request.startsWith("CONNECT " + address.getHost() + ":443 HTTP/1.1\r\n"), request);
            assertFalse(request.contains("7f3a91c4"), request);
            assertFalse(request.contains("\r\nAuthorization"), request);
        });
        if (number > 1) {
            assertFalse(host.requests().get(0).contains("Authorization"), "the first request must not contain a login");
        }
    }

    /**
     * The table of R16. The columns: the headers of the proxy, separated by a semicolon; the property, or {@code -} if
     * it is not set; the user and the password in Maven's settings; what the plugin does.
     */
    @ParameterizedTest(name = "{0} | {1} | {2}")
    @CsvSource(
            delimiter = '|',
            quoteCharacter = '\0',
            nullValues = "-",
            value = {
                "Basic realm=\"x\"                               | -               | right | LOGS_IN",
                "Basic realm=\"x\"                               | -               | wrong | NOT_ACCEPTED",
                "Basic realm=\"x\"                               | -               | none  | NO_USER",
                "basic realm=\"x\"                               | -               | right | LOGS_IN",
                "Negotiate; Basic realm=\"x\"                    | -               | right | LOGS_IN",
                "Negotiate, Basic realm=\"x\"                    | -               | right | LOGS_IN",
                "Basic realm=\"Digest, NTLM\"                    | -               | right | LOGS_IN",
                "Basic realm=\"a\\\", NTLM, b\"                 | -               | right | LOGS_IN",
                "Digest realm=\"x\", nonce=\"1\"                 | -               | right | NOT_BASIC",
                "Digest realm=\"x\", nonce=\"1\"                 | -               | none  | NOT_BASIC",
                "NTLM; Negotiate                                 | empty | right | NOT_BASIC",
                "Digest realm=\"Basic\", nonce=\"1\"             | empty | right | NOT_BASIC",
                "Digest realm=\"x\", nonce=\"1\"; Basic realm=\"x\" | -            | right | SAFER_METHOD",
                "Digest realm=\"x\", nonce=\"1\", Basic realm=\"x\" | -            | right | SAFER_METHOD",
                "Basic realm=\"x\"; NTLM                         | -               | right | SAFER_METHOD",
                "BASIC realm=\"x\"; ntlm                         | -               | right | SAFER_METHOD",
                "Digest realm=\"x\", nonce=\"1\"; Basic realm=\"x\" | -            | none  | NO_USER",
                "Digest realm=\"x\", nonce=\"1\"; Basic realm=\"x\" | empty | right | LOGS_IN",
                "Digest realm=\"x\", nonce=\"1\"; Basic realm=\"x\" | empty | wrong | NOT_ACCEPTED",
                "NTLM; Basic realm=\"x\"                         | Digest, NTLM    | right | LOGS_IN",
                "Basic realm=\"x\"                               | empty | right | LOGS_IN",
                "Basic realm=\"x\"                               | empty | none  | NO_USER",
                "Basic realm=\"x\"                               | Basic           | right | FORBIDDEN",
                "Basic realm=\"x\"                               | digest , bAsic  | right | FORBIDDEN",
                "Digest realm=\"x\", nonce=\"1\"; Basic realm=\"x\" | Basic        | right | FORBIDDEN",
                "Basic realm=\"x\"                               | Basic           | none  | NO_USER",
                "Basic realm=\"x\"                               | Basics          | right | LOGS_IN"
            })
    void logsInOnlyWhereThisIsSafe(String offers, String value, String login, String expected) throws Exception {
        String property = "empty".equals(value) ? "" : value;
        host.requireLogin("somebody:secret");
        host.offer(List.of(offers.split(";")).stream()
                .map(offer -> "Proxy-Authenticate: " + offer.strip())
                .toArray(String[]::new));
        property(property);

        AtomicInteger bodies = new AtomicInteger();
        Attempts attempts =
                call(login.equals("none") ? "" : "somebody", login.equals("right") ? "secret" : "wrong", LONG, bodies);

        Answer answer = attempts.last();
        assertEquals(1, attempts.number(), "a refusal must not lead to another attempt");
        assertEquals(Failure.NONE, answer.failure());
        if (expected.equals("LOGS_IN")) {
            checkRequests(2, 1);
            assertEquals(Optional.empty(), answer.proxyRefusal());
            assertTrue(answer.bodyRequested());
            assertEquals(1, part.begunUploads());
        } else {
            Reason reason = Reason.valueOf(expected);
            boolean sent = reason == Reason.NOT_ACCEPTED;
            checkRequests(sent ? 2 : 1, sent ? 1 : 0);
            ProxyRefusal refusal = answer.proxyRefusal().orElseThrow();
            assertEquals(reason, refusal.reason());
            assertEquals(!login.equals("none"), refusal.hasUser());
            assertEquals(property != null, refusal.propertyIsSet());
            assertFalse(answer.bodyRequested());
            assertEquals(407, answer.status());
            assertEquals(0, part.begunUploads());
        }
        assertEquals(host.requests().size(), bodies.get(), "each request needs a body of its own");
        assertEquals(property, System.getProperty(PROPERTY));
    }

    @Test
    void encodesTheLoginAsMavenDoes() throws Exception {
        property(null);
        host.requireLogin("j\u00F6rg:p\u00E4ss:w\u00F6rd");

        assertEquals(
                Optional.empty(),
                call("j\u00F6rg", "p\u00E4ss:w\u00F6rd").last().proxyRefusal());

        String login = Base64.getEncoder()
                .encodeToString("j\u00F6rg:p\u00E4ss:w\u00F6rd".getBytes(StandardCharsets.ISO_8859_1));
        assertTrue(host.requests().get(1).contains("\r\nProxy-Authorization: Basic " + login + "\r\n"));
    }

    @Test
    void sendsAnEmptyPasswordIfMavenHasNone() throws Exception {
        property(null);
        host.requireLogin("somebody:");

        assertEquals(Optional.empty(), call("somebody", "").last().proxyRefusal());

        checkRequests(2, 1);
    }

    /** Each answer of the proxy alone is fast enough, but not both together. */
    @Test
    void bothCallsShareTheLimitForTheConnection() throws Exception {
        property(null);
        host.requireLogin("somebody:secret");
        host.delay(Duration.ofMillis(1300));
        ProxySetting proxy = new ProxySetting("127.0.0.1", mock.proxyPort(), "somebody", "secret");
        Transport transport = new Transport(Duration.ofSeconds(2), LONG, any -> Optional.of(proxy));

        Answer answer = mock.tls()
                .whileTrusted(() -> transport
                        .post(address, Map.of(), () -> BodyPublishers.ofString("{}"), any -> false)
                        .last());

        assertEquals(Failure.CONNECT_LIMIT, answer.failure());
        assertFalse(answer.bodyRequested());
        assertEquals(0, part.begunUploads());
    }

    /** The client has asked for the body, so this is no proxy, whatever the answer says. */
    @ParameterizedTest
    @ValueSource(strings = {"without a proxy", "through a proxy", "after a login"})
    void takesA407OfTheServerForItsAnswer(String way) throws Exception {
        property(null);
        part.answerUploads(MockAnswer.of(407, "a text").header("Proxy-Authenticate", "Basic realm=\"x\""));
        if (way.equals("after a login")) {
            host.requireLogin("somebody:secret");
        }
        Answer answer;
        if (way.equals("without a proxy")) {
            URI direct = URI.create(mock.address(address.getPath().split("/")[1]) + "/v1/upload/sbom");
            answer = new Transport(LONG, LONG, any -> Optional.empty())
                    .post(direct, Map.of(), () -> BodyPublishers.ofString("{}"), any -> false)
                    .last();
        } else {
            answer = call("somebody", "secret").last();
        }

        assertEquals(407, answer.status());
        assertTrue(answer.bodyRequested());
        assertEquals(Optional.empty(), answer.proxyRefusal());
        assertEquals("a text", new String(answer.body(), StandardCharsets.UTF_8));
        assertEquals(1, part.begunUploads());
        assertEquals(
                way.equals("without a proxy") ? 0 : way.equals("through a proxy") ? 1 : 2,
                host.requests().size());
    }

    // The header Proxy-Authenticate (RFC 9110, section 11.6.1)

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            quoteCharacter = '\0',
            value = {
                "Basic realm=\"x\"                                                    | Basic",
                "basic                                                                | basic",
                "Negotiate, Basic realm=\"a, b\"                                      | Negotiate Basic",
                "Digest realm=\"x\", qop=\"auth, auth-int\", nonce=\"1\", Basic realm=\"y\" | Digest Basic",
                "Newauth realm=\"apps\", type=1, title=\"Login to \\\"apps\\\"\", Basic realm=\"simple\" | Newauth Basic",
                "Basic realm=\"say \\\"Digest, NTLM\\\", please\"                     | Basic",
                "Basic realm=\"a\\\\\", NTLM                                          | Basic NTLM",
                "NTLM TlRMTVNTUAACAAAA==, Negotiate oRQwEg=                           | NTLM Negotiate",
                "Digest nonce = \"1\", opaque = \"2\", BASIC realm = \"y\"            | Digest BASIC",
                ", ,Basic,,Basic realm=\"y\",                                         | Basic",
                "Digest realm=\"never closed, Basic realm=x                           | Digest",
                "realm=\"x\"                                                          | "
            })
    void readsTheMethodsOfOneHeader(String header, String expected) {
        assertEquals(expected == null ? List.of() : List.of(expected.split(" ")), ProxyLogin.methods(List.of(header)));
    }

    @Test
    void readsTheMethodsOfSeveralHeaders() {
        assertEquals(
                List.of("NTLM", "Negotiate", "Basic"),
                ProxyLogin.methods(List.of("NTLM", "Negotiate", "ntlm", "Basic realm=\"x\"")));
        assertEquals(List.of(), ProxyLogin.methods(List.of()));
        assertEquals(List.of(), ProxyLogin.methods(List.of("")));
    }

    /** A header as long as the JDK accepts it. */
    @Test
    void aHostileHeaderTakesNoTime() {
        for (String piece : List.of(",", "\"", "a ", " ", "a=", "\\\"", "a,", "\"a, ")) {
            String header = "Basic " + piece.repeat(400_000 / piece.length());
            assertTimeout(Duration.ofSeconds(2), () -> ProxyLogin.methods(List.of(header)));
        }
    }

    // The property of the JDK

    @Test
    void neverPrintsTheLogin() {
        ProxySetting proxy = new ProxySetting("proxy.example.org", 3128, "somebody", "secret");

        assertEquals("proxy.example.org:3128", proxy.toString());
    }

    @Test
    void removesThePropertyAfterItsUse() {
        property(null);

        ProxyLogin.allowBasic(List.of(new ProxySetting("proxy.example.org", 3128, "somebody", "")));

        assertNull(System.getProperty(PROPERTY));
    }
}
