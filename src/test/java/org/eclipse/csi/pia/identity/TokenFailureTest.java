package org.eclipse.csi.pia.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.eclipse.csi.pia.identity.TokenFailure.Reason;
import org.eclipse.csi.pia.mock.MockAnswer;
import org.eclipse.csi.pia.mock.MockPia;
import org.eclipse.csi.pia.mock.Tokens;
import org.eclipse.csi.pia.transport.ProxyRefusal;
import org.eclipse.csi.pia.transport.Transport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** contracts/identity-token.md, "Messages when there is no token to send"; 001, FR-011, FR-016 and SC-006. */
class TokenFailureTest {
    private static final String ALONE = "without quotes, Bearer or JSON around it";
    private static final String RIGHT = "only to the publication job";

    /** Each row of the table: the reason, the fact and the parts of the correction. */
    static Stream<Arguments> rows() {
        return Stream.of(
                row(
                        Reason.NO_WAY,
                        "offers no request for a token to this job",
                        "id-token: write",
                        "GitHub Actions and Gitea",
                        "Forgejo",
                        "enable-openid-connect: true",
                        RIGHT,
                        "every job with this right can publish",
                        "PIA_ID_TOKEN",
                        "<tokenSource>"),
                row(
                        Reason.NO_RIGHT,
                        "this job may not request a token",
                        "id-token: write",
                        "enable-openid-connect: true",
                        RIGHT),
                row(Reason.NO_VARIABLE, "missing or empty", "id_tokens", "withCredentials", "calls Maven"),
                row(Reason.NO_FILE, "does not exist", "in the same job before Maven is called", "who may read it"),
                row(Reason.NO_REGULAR_FILE, "no regular file", "in the same job", "who may read it"),
                row(Reason.UNREADABLE_FILE, "cannot be read", "in the same job", "who may read it"),
                row(Reason.EMPTY_FILE, "is empty", "in the same job", "who may read it"),
                row(Reason.TOO_LONG, "longer than 64 KiB", ALONE, "in the same job"),
                row(Reason.SERVICE_ADDRESS, "cannot be used", "HTTPS", "changed this variable"),
                row(Reason.CREDENTIAL, "characters that an HTTP header cannot have", "changed this variable"),
                row(
                        Reason.SERVICE_FAILED,
                        "no usable answer",
                        "Start the job again",
                        "status of the platform",
                        "proxy"),
                row(
                        Reason.SERVICE_NOT_VERIFIED,
                        "cannot be verified, so the credential was not sent",
                        "First check whether a step of the job has changed the variable ACTIONS_ID_TOKEN_REQUEST_URL",
                        "only if it belongs to your own organization or to the operator of the CI platform",
                        "never from this connection"),
                row(Reason.REDIRECT, "has not followed", "address of the platform", "proxy"),
                row(Reason.REFUSED, "refuses", "still running", "right to request a token", "only in the publication"),
                row(Reason.NO_TOKEN_IN_ANSWER, "no token", "operators of the CI platform"),
                row(Reason.INTERRUPTED, "stopped", "Start the job again"),
                row(Reason.CHARACTERS, "not a token, because it contains", ALONE),
                row(Reason.PARTS, "not a token, because it does not have three parts", ALONE),
                row(Reason.CONTENT, "not a token, because its first two parts", ALONE),
                row(Reason.ENCRYPTED, "encrypted", "signed token"),
                row(Reason.NOT_SIGNED, "not signed", "identity token of the CI platform"),
                row(Reason.NO_AUDIENCE, "names no audience", "where the token is created", "<audience>"),
                row(Reason.OTHER_AUDIENCE, "names another audience", "where the token is created", "<audience>"));
    }

    private static Arguments row(Reason reason, String fact, String... correction) {
        return Arguments.of(reason, fact, List.of(correction));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rows")
    void namesTheWayTheFactAndTheCorrection(Reason reason, String fact, List<String> correction) {
        List<String> lines = new TokenFailure(reason, "the source \"x\"", "a detail").explanation();

        assertEquals(2, lines.size());
        assertTrue(lines.get(0).startsWith("The source \"x\": "), lines.get(0));
        assertTrue(lines.get(0).contains(fact), lines.get(0));
        assertTrue(lines.get(0).endsWith(" (a detail)."), lines.get(0));
        assertTrue(lines.get(1).startsWith("What to do next: "), lines.get(1));
        correction.forEach(part -> assertTrue(lines.get(1).contains(part), () -> part + " in " + lines.get(1)));
    }

    @Test
    void theTableContainsEveryReason() {
        Set<Object> reasons = rows().map(row -> row.get()[0]).collect(Collectors.toSet());
        reasons.add(Reason.PROXY_LOGIN); // The next test.
        assertEquals(Set.of(Reason.values()), reasons);
    }

    /** The same facts as for a call to PIA, with the proxy and its methods. */
    @Test
    void saysWhyThereWasNoLoginAtTheProxy() {
        ProxyRefusal refusal =
                new ProxyRefusal(List.of("Digest", "x\u202e"), ProxyRefusal.Reason.NOT_BASIC, true, false);

        assertEquals(
                List.of(
                        "The token service a.example.org: the proxy \"p:1\" asks for a login before it connects, so the"
                                + " credential was not sent (status 407).",
                        "It offers \"Digest, x\\u202E\". The plugin supports only the method Basic, so it has not sent"
                                + " the password.",
                        "What to do next: Use a proxy that offers Basic or needs no login."),
                new TokenFailure("the token service a.example.org", "\"p:1\"", "status 407", refusal).explanation());
    }

    @Test
    void leavesOutTheBracketsIfThereIsNothingToAdd() {
        assertEquals(
                "The environment variable A: it is missing or empty.",
                new TokenFailure(Reason.NO_VARIABLE, "the environment variable A", "")
                        .explanation()
                        .get(0));
    }

    /** Real failures, because the way of the token adds the source and the detail. */
    @Test
    void neverShowsASecret(@TempDir Path folder) throws Exception {
        String secret = "Secret7f3a91c4";
        String other = Tokens.token("a", "b", "c", "d-" + secret, "e");
        Files.writeString(folder.resolve("token"), other);
        MockPia mock = MockPia.shared();
        MockPia.Part part = mock.part("token-failure");
        part.answerTokenRequests(
                MockAnswer.of(404, secret),
                MockAnswer.of(302, secret).header("Location", "https://" + secret + ".example.org"),
                MockAnswer.of(200, "{\"value\":\"" + secret + "\"}"),
                MockAnswer.of(200, "{\"value\":\"" + other + "\"}"));
        Map<String, String> request = Map.of(
                "ACTIONS_ID_TOKEN_REQUEST_URL",
                mock.address("token-failure") + "/token?" + secret,
                "ACTIONS_ID_TOKEN_REQUEST_TOKEN",
                secret);

        for (int number = 0; number < 4; number++) {
            check(secret, other, message(Optional.empty(), request, folder));
        }
        check(secret, other, message(Optional.empty(), Map.of("PIA_ID_TOKEN", secret), folder));
        check(secret, other, message(Optional.of("env:A"), Map.of("A", other), folder));
        String file = message(Optional.of("file:token"), Map.of(), folder);
        check(secret, other, file);
        assertTrue(file.contains("(expected \"pia.example.org\", but the token names \"a\", \"b\", \"c\" and 2 more)"));
    }

    private static String message(Optional<String> way, Map<String, String> environment, Path folder) {
        Transport transport = new Transport(Duration.ofSeconds(5), Duration.ofSeconds(5), any -> Optional.empty());
        TokenSource source = TokenSource.choose(way, environment, folder, transport, true);
        TokenFailure failure = assertThrows(TokenFailure.class, () -> source.obtain("pia.example.org"));
        assertNull(failure.getCause());
        return failure.getMessage() + "\n" + String.join("\n", failure.explanation());
    }

    private static void check(String secret, String token, String message) {
        assertFalse(message.contains(secret), message);
        Arrays.stream(token.split("\\.")).forEach(part -> assertFalse(message.contains(part), message));
    }
}
