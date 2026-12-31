package org.eclipse.csi.pia.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.eclipse.csi.pia.identity.TokenFailure;
import org.eclipse.csi.pia.identity.TokenSource;
import org.eclipse.csi.pia.mock.MockAnswer;
import org.eclipse.csi.pia.mock.MockPia;
import org.eclipse.csi.pia.mock.Tokens;
import org.eclipse.csi.pia.service.Outcome.Category;
import org.eclipse.csi.pia.service.Outcome.Result;
import org.eclipse.csi.pia.transport.ProxySetting;
import org.eclipse.csi.pia.transport.Transport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** contracts/pia-sbom-upload.md, "How the plugin reads the answer"; FR-025, FR-026, FR-028 and FR-029. */
class OutcomeTest {
    private static final String STORED = "{\"polling_url\":\"https://sbom.example.org/api/v1/bom/token/1\"}";
    private static final String HIDDEN = "not shown, because it repeats a part of the token";

    private MockPia mock;
    private String name;
    private String token;

    @BeforeEach
    void prepare(TestInfo test) throws IOException {
        mock = MockPia.shared();
        name = "outcome-" + test.getTestMethod().orElseThrow().getName().toLowerCase(Locale.ROOT);
        mock.part(name).reset();
        token = Tokens.token(MockPia.AUDIENCE);
    }

    /** The limits are long, so that a slow machine does not change a result. */
    private Outcome send(String endpoint, ProxySetting proxy) throws TokenFailure {
        return send(endpoint, proxy, Duration.ofSeconds(20));
    }

    private Outcome send(String endpoint, ProxySetting proxy, Duration answerLimit) throws TokenFailure {
        Transport transport = new Transport(Duration.ofSeconds(20), answerLimit, any -> Optional.ofNullable(proxy));
        TokenSource source =
                TokenSource.choose(Optional.of("env:TOKEN"), Map.of("TOKEN", token), Path.of(""), transport, true);
        return new PiaClient(endpoint, transport)
                .send(source.obtain(MockPia.AUDIENCE), new SbomUpload("a", "1", true, new byte[] {'{', '}'}));
    }

    private Outcome after(MockAnswer answer) throws TokenFailure {
        mock.part(name).answerUploads(answer);
        return send(mock.address(name), null);
    }

    private static void assertOutcome(Category category, Result result, Outcome outcome) {
        assertEquals(category + " " + result, outcome.category() + " " + outcome.result());
    }

    /** Every body would fit another row better, so only the status can have decided. */
    @ParameterizedTest
    @CsvSource({
        "300, REDIRECT,                        NOT_PUBLISHED",
        "302, REDIRECT,                        NOT_PUBLISHED",
        "307, REDIRECT,                        NOT_PUBLISHED",
        "399, REDIRECT,                        NOT_PUBLISHED",
        "400, REFUSAL,                         NOT_PUBLISHED",
        "401, AUTHENTICATION_OR_AUTHORIZATION, NOT_PUBLISHED",
        "403, REFUSAL,                         NOT_PUBLISHED",
        "404, REFUSAL,                         NOT_PUBLISHED",
        "407, REFUSAL,                         NOT_PUBLISHED",
        "413, REFUSAL,                         NOT_PUBLISHED",
        "422, INVALID_REQUEST,                 NOT_PUBLISHED",
        "429, REFUSAL,                         NOT_PUBLISHED",
        "499, REFUSAL,                         NOT_PUBLISHED",
        "500, SERVER_ERROR,                    UNKNOWN",
        "502, SERVER_ERROR,                    UNKNOWN",
        "503, SERVER_ERROR,                    UNKNOWN",
        "599, SERVER_ERROR,                    UNKNOWN",
        "201, UNEXPECTED_ANSWER,               UNKNOWN",
        "202, UNEXPECTED_ANSWER,               UNKNOWN",
        "600, UNEXPECTED_ANSWER,               UNKNOWN",
        "999, UNEXPECTED_ANSWER,               UNKNOWN"
    })
    void onlyTheStatusDecides(int status, Category category, Result result) throws TokenFailure {
        for (String body : List.of(STORED, "{\"detail\":\"Invalid token\"}", "{\"detail\":\"Bad Gateway\"}")) {
            Outcome outcome = after(MockAnswer.of(status, body));

            assertOutcome(category, result, outcome);
            assertEquals(status, outcome.status());
            assertEquals("", outcome.followUpAddress());
            assertEquals("", outcome.failure());
            assertEquals(1, outcome.attempts());
            assertTrue(outcome.serverMayHaveToken());
        }
    }

    @Test
    void acceptsTheAnswerThatPiaDocuments() throws TokenFailure {
        Outcome outcome = after(MockAnswer.of(200, STORED).header("X-Request-ID", "0123456789abcdef"));

        assertOutcome(Category.SUCCESS, Result.ACCEPTED, outcome);
        assertEquals("\"https://sbom.example.org/api/v1/bom/token/1\"", outcome.followUpAddress());
        assertEquals("\"0123456789abcdef\"", outcome.requestId());
        assertTrue(outcome.requestIdOfPia());
        assertEquals("", outcome.explanation());
    }

    /** The mock names its forbidden port in {@code polling_url}. */
    @Test
    void neverCallsTheFollowUpAddress() throws TokenFailure {
        int before = mock.forbidden().connections();

        Outcome outcome = send(mock.address(name), null);

        assertOutcome(Category.SUCCESS, Result.ACCEPTED, outcome);
        assertTrue(outcome.followUpAddress().contains(":" + mock.forbidden().port() + "/"));
        assertEquals(before, mock.forbidden().connections());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "ok",
                "[" + STORED + "]",
                "{}",
                "{\"polling_url\":null}",
                "{\"polling_url\":7}",
                "{\"polling_url\":\"\"}",
                "{\"polling_url\":\"/api/v1/bom\"}",
                "{\"polling_url\":\"https://\"}",
                "{\"polling_url\":\"https:///api\"}",
                "{\"polling_url\":\"ftp://sbom.example.org\"}",
                "{\"polling_url\":\"see https://sbom.example.org\"}",
                "{\"result\":" + STORED + "}",
                STORED + STORED
            })
    void doesNotTrustAnyOther200(String body) throws TokenFailure {
        assertOutcome(Category.UNEXPECTED_ANSWER, Result.UNKNOWN, after(MockAnswer.of(200, body)));
    }

    @Test
    void readsNoMoreThan64KiB() throws TokenFailure {
        String spaces = " ".repeat(64 * 1024);

        assertOutcome(Category.UNEXPECTED_ANSWER, Result.UNKNOWN, after(MockAnswer.of(200, STORED + spaces)));
        assertOutcome(Category.UNEXPECTED_ANSWER, Result.UNKNOWN, after(MockAnswer.endless(200)));

        Outcome refusal = after(MockAnswer.of(413, "x".repeat(70_000)));
        assertOutcome(Category.REFUSAL, Result.NOT_PUBLISHED, refusal);
        assertEquals("\"" + "x".repeat(500) + "\" (cut, it has 65536 characters)", refusal.explanation());
    }

    @Test
    void doesNotKnowTheResultWithoutACompleteAnswer() throws TokenFailure {
        List<Outcome> outcomes = new ArrayList<>();
        outcomes.add(after(MockAnswer.cutAfter(0)));
        outcomes.add(after(MockAnswer.cutAfterTheRequest()));
        outcomes.add(after(MockAnswer.cutInside(200, STORED)));
        outcomes.add(after(MockAnswer.cutInside(401, "{\"detail\":\"Invalid token\"}")));
        mock.part(name).answerUploads(MockAnswer.of(200, STORED).after(Duration.ofSeconds(4)));
        outcomes.add(send(mock.address(name), null, Duration.ofSeconds(1)));

        for (Outcome outcome : outcomes) {
            assertOutcome(Category.TRANSPORT_ERROR, Result.UNKNOWN, outcome);
            assertEquals(0, outcome.status());
            assertEquals("", outcome.requestId() + outcome.explanation() + outcome.followUpAddress());
            assertEquals("", outcome.proxy());
            assertFalse(outcome.versionPossible());
            assertFalse(outcome.notVerified());
            assertTrue(outcome.serverMayHaveToken());
        }
        assertEquals(
                "the connection was lost before the answer was complete",
                outcomes.get(1).failure());
        assertEquals(
                "there was no complete answer within the time limit",
                outcomes.get(4).failure());
    }

    @Test
    void knowsThatNothingWasSentToAnUnverifiedServer() throws TokenFailure {
        Outcome outcome = send("https://localhost:" + mock.tlsPort() + "/" + name, null);

        assertOutcome(Category.TRANSPORT_ERROR, Result.NOT_PUBLISHED, outcome);
        assertEquals("the identity of the server cannot be verified", outcome.failure());
        assertTrue(outcome.notVerified());
        assertFalse(outcome.serverMayHaveToken());
        assertEquals(1, outcome.attempts());
        assertEquals(0, mock.part(name).begunUploads());
    }

    /** The proxy has done its work, so it is no possible cause. */
    @Test
    void namesNoProxyOnceThereWasAConnection() throws Exception {
        ProxySetting proxy = new ProxySetting("127.0.0.1", mock.proxyPort(), "", "");
        mock.part(name).answerUploads(MockAnswer.cutAfterTheRequest());

        Outcome outcome = mock.tls().whileTrusted(() -> send("https://" + name + ".pia.example.org/" + name, proxy));

        assertOutcome(Category.TRANSPORT_ERROR, Result.UNKNOWN, outcome);
        assertEquals("", outcome.proxy());
        // The tests switch on a property with which the JDK opens a second tunnel. It gets nothing to send there.
        assertFalse(mock.proxy().host(name).requests().isEmpty());
        assertEquals(1, mock.part(name).begunUploads());
    }

    @Test
    void knowsThatNothingWasSentIfAProxyAsksForALogin() throws TokenFailure {
        mock.proxy().host(name).requireLogin("somebody:secret");
        ProxySetting proxy = new ProxySetting("127.0.0.1", mock.proxyPort(), "", "");

        Outcome outcome = send("https://" + name + ".pia.example.org", proxy);

        assertOutcome(Category.TRANSPORT_ERROR, Result.NOT_PUBLISHED, outcome);
        assertEquals("the proxy asks for a login", outcome.failure());
        assertEquals("\"127.0.0.1:" + mock.proxyPort() + "\"", outcome.proxy());
        assertFalse(outcome.serverMayHaveToken());
        assertFalse(outcome.versionPossible());
        assertEquals("", outcome.requestId() + outcome.explanation() + outcome.location());
        assertEquals(1, outcome.attempts());
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "{\"detail\":\"Invalid token\"} | \"Invalid token\"",
                "{\"detail\":\" a \\n b \"} | \"a \\u000A b\"",
                "{\"detail\":\"Invalid SBOM\",\"errors\":[\"$.bom: a\",\"$.name: b\"]} | \"Invalid SBOM $.bom: a; $.name: b\"",
                "{\"detail\":\"Invalid SBOM\",\"errors\":[]} | \"Invalid SBOM\"",
                "{\"detail\":\"Invalid SBOM\",\"errors\":\"a\"} | \"Invalid SBOM\"",
                "{\"detail\":[{\"type\":\"t\",\"loc\":[\"body\",\"bom\",0],\"msg\":\"Field required\"},"
                        + "{\"loc\":[\"header\"],\"msg\":\"b\",\"ctx\":{}}]} | \"body.bom.0: Field required; header: b\"",
                "{\"detail\":[\"a\",{\"loc\":\"b\"},{\"loc\":[\"c\"]}]} | \"a; {loc=b}; {loc=[c]}\"",
                "{\"detail\":{\"a\":1}} | \"{\\u0022detail\\u0022:{\\u0022a\\u0022:1}}\"",
                "[\"detail\"] | \"[\\u0022detail\\u0022]\"",
                "Internal Server Error | \"Internal Server Error\"",
                "'::error::a ##[error]' | \":\\u003Aerror:\\u003Aa #\\u0023[error]\"",
                "{\"detail\":\"\"} | ''",
                "'' | ''"
            })
    void showsTheExplanationOfTheServer(String body, String explanation) throws TokenFailure {
        assertEquals(explanation, after(MockAnswer.of(400, body)).explanation());
    }

    @Test
    void namesTheRequestIdAndWhetherItCanComeFromPia() throws TokenFailure {
        MockAnswer refusal = MockAnswer.of(401, "");
        assertEquals("", after(refusal.header("X-Request-ID", null)).requestId());
        assertFalse(after(refusal.header("X-Request-ID", null)).requestIdOfPia());
        for (String other : List.of("0123456789ABCDEF", "0123456789abcde", "0123456789abcdef0", "gateway-7")) {
            Outcome outcome = after(refusal.header("X-Request-ID", other));
            assertEquals("\"" + other + "\"", outcome.requestId());
            assertFalse(outcome.requestIdOfPia());
        }
    }

    @Test
    void namesTheAddressOfARedirect() throws TokenFailure {
        assertEquals(
                "\"https://login.example.org/\"",
                after(MockAnswer.redirect(302, "https://login.example.org/")).location());
        assertEquals("", after(MockAnswer.of(302, "")).location());
        assertEquals(
                "",
                after(MockAnswer.redirect(401, "https://login.example.org/")).location());
        assertEquals(List.of(), mock.part(name).otherRequests());
    }

    /** FR-028: the service behind PIA creates the version before it looks at the SBOM. */
    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "400 | {\"detail\":\"a\"}      | true",
                "401 | {\"detail\":\"a\"}      | true",
                "403 | ''                      | true",
                "404 | {\"detail\":[]}         | true",
                "422 | {\"detail\":[]}         | false",
                "422 | {\"detail\":\"a\"}      | true",
                "422 | a                       | true",
                "500 | Internal Server Error   | true",
                "502 | {\"detail\":\"a\"}      | true",
                "200 | a                       | false",
                "302 | ''                      | false",
                "600 | ''                      | false"
            })
    void tellsWhetherTheVersionMayExistWithoutAnSbom(int status, String body, boolean possible) throws TokenFailure {
        assertEquals(possible, after(MockAnswer.of(status, body)).versionPossible());
    }

    @Test
    void showsNoTextThatRepeatsThePartOfAToken() throws TokenFailure {
        String part = token.substring(60, 80);
        String address = "https://login.example.org/?a=" + part;

        Outcome refusal = after(MockAnswer.of(401, "{\"detail\":\"Invalid token " + part + "\"}")
                .header("X-Request-ID", part));
        assertEquals(HIDDEN, refusal.explanation());
        assertEquals(HIDDEN, refusal.requestId());
        assertFalse(refusal.requestIdOfPia());
        assertEquals(HIDDEN, after(MockAnswer.redirect(302, address)).location());
        Outcome accepted = after(MockAnswer.of(200, "{\"polling_url\":\"" + address + "\"}"));
        assertOutcome(Category.SUCCESS, Result.ACCEPTED, accepted);
        assertEquals(HIDDEN, accepted.followUpAddress());
    }
}
