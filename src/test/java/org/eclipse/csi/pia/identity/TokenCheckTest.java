package org.eclipse.csi.pia.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import org.eclipse.csi.pia.identity.TokenFailure.Reason;
import org.eclipse.csi.pia.mock.Tokens;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** contracts/identity-token.md, "The check before the token is sent"; 001, FR-012, FR-013 and SC-002. */
class TokenCheckTest {
    private static final String AUDIENCE = "pia.example.org";
    private static final String HEADER = "{\"alg\":\"RS256\"}";
    private static final String CLAIMS = "{\"aud\":\"pia.example.org\"}";

    private static IdentityToken check(String value) throws TokenFailure {
        return TokenCheck.check(value, "the source", AUDIENCE);
    }

    /** No failure may show the value, not even a part of it. */
    private static TokenFailure failure(String value) {
        TokenFailure failure = assertThrows(TokenFailure.class, () -> check(value));
        assertEquals("the source", failure.source());
        assertNull(failure.getCause());
        for (String part : value.strip().split("[.\\s]+")) {
            assertFalse(part.length() > 5 && failure.getMessage().contains(part), failure.getMessage());
        }
        return failure;
    }

    private static String encode(String text) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void acceptsATokenForTheAudience() throws TokenFailure {
        String value = Tokens.token(AUDIENCE);

        IdentityToken token = check(value);

        assertEquals(value, token.value());
        assertEquals("the source", token.source());
        assertEquals(List.of(AUDIENCE), token.audiences());
    }

    @ParameterizedTest
    @ValueSource(strings = {"%s\n", "\r\n%s\r\n", "  \t%s ", "\n\n%s\n\n"})
    void removesWhiteSpaceAtBothEnds(String form) throws TokenFailure {
        String value = Tokens.token(AUDIENCE);

        assertEquals(value, check(form.formatted(value)).value());
    }

    /** Only PIA can judge these. */
    @Test
    void leavesEverythingElseToPia() throws TokenFailure {
        check(Tokens.token("an-unknown-workload", Instant.EPOCH, AUDIENCE));
        check(Tokens.token("known", Instant.MAX.minusSeconds(1), "another", AUDIENCE, "one-more"));
        check(Tokens.jwt("{\"alg\":\"HS256\"}", CLAIMS));
        check(Tokens.jwt("{\"alg\":\"a new one\",\"typ\":7,\"x\":[{\"a\":null}]}", CLAIMS));
        check(Tokens.jwt(HEADER, "{\"iss\":\"https://unknown.example.org\",\"aud\":\"pia.example.org\"}"));
        check(Tokens.jwt(HEADER, "{\"iss\":5,\"exp\":\"never\",\"nbf\":99999999999,\"aud\":[\"pia.example.org\"]}"));
        check(Tokens.jwt(" " + HEADER + "\n", "\n" + CLAIMS));
        check(encode(HEADER) + "." + encode(CLAIMS) + ".AA");
    }

    @Test
    void limitsTheLength() throws TokenFailure {
        String start = encode(HEADER) + "." + encode(CLAIMS) + ".";
        String longest = start + "A".repeat(65_536 - start.length() - 65_536 % 4);

        assertEquals(longest, check(longest + "\n").value());
        assertEquals(
                Reason.TOO_LONG,
                failure(start + "A".repeat(65_540 - start.length())).reason());
        assertEquals(Reason.TOO_LONG, failure("a b".repeat(30_000)).reason());
    }

    /** The other secrets of a job, and a token that is packed into something else. */
    @Test
    void refusesWhatIsNoToken() {
        String token = Tokens.token(AUDIENCE);
        for (String value : List.of(
                "Bearer " + token,
                "bearer:" + token,
                "\"" + token + "\"",
                "'" + token + "'",
                "{\"count\":1,\"value\":\"" + token + "\"}",
                "PIA_ID_TOKEN=" + token,
                token.replaceFirst("\\.", ".\n"),
                token.replaceFirst("\\.", " ."),
                token + "=",
                token + "\u0000",
                token.replaceFirst(".$", "é"),
                "\uFEFF" + token,
                "${env.PIA_ID_TOKEN}",
                "$PIA_ID_TOKEN",
                "pass word",
                "p@ssw0rd!",
                "-----BEGIN PRIVATE KEY-----\nMIIEvQIBADANBg\n-----END PRIVATE KEY-----")) {
            assertEquals(Reason.CHARACTERS, failure(value).reason(), value);
        }
        for (String value : List.of(
                "",
                " \n",
                "password",
                "ghp_0123456789abcdefghijABCDEFGHIJ012345",
                "glpat-0123456789abcdefghij",
                "0b0c4a5e-0f7f-4b5e-9f0a-3c1d2e4f5a6b",
                token.substring(0, token.lastIndexOf('.')),
                token.substring(0, token.indexOf('.')),
                token + ".",
                "." + token,
                "a.b",
                "a.b.c.d",
                "a.b.c.d.e.f")) {
            assertEquals(Reason.PARTS, failure(value).reason(), value);
        }
        for (String value : List.of(
                "ghs_" + token,
                "..",
                "pia.example.org",
                "1.2.3",
                "glcbt-64_abcdefgh.0123456789.abcdef",
                token.replaceFirst("^...", ""),
                token.replaceFirst("^", "A"),
                token.replaceFirst("\\...", "."),
                "." + encode(CLAIMS) + ".AAAA",
                encode(HEADER) + "..AAAA")) {
            assertEquals(Reason.CONTENT, failure(value).reason(), value);
        }
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "[]",
                "\"text\"",
                "null",
                "5",
                "",
                "{",
                "{} {}",
                "{\"a\":1,\"a\":1}",
                "{\"alg\":\"RS256\",\"alg\":\"none\"}",
                "{\"aud\":\"pia.example.org\",\"aud\":\"other\"}",
                "{\"a\":{\"b\":1,\"b\":2}}"
            })
    void refusesPartsThatAreNotOneObject(String part) {
        assertEquals(Reason.CONTENT, failure(Tokens.jwt(part, CLAIMS)).reason());
        assertEquals(Reason.CONTENT, failure(Tokens.jwt(HEADER, part)).reason());
    }

    @Test
    void refusesAnEncryptedToken() {
        assertEquals(
                Reason.ENCRYPTED,
                failure(encode("{\"alg\":\"RSA-OAEP\",\"enc\":\"A256GCM\"}") + ".AAAA.BBBB.CCCC.DDDD")
                        .reason());
        assertEquals(
                Reason.ENCRYPTED,
                failure(encode("{\"alg\":\"dir\"}") + "..BBBB.CCCC.DDDD").reason());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{}",
                "{\"alg\":\"none\"}",
                "{\"alg\":\"None\"}",
                "{\"alg\":\"NONE\"}",
                "{\"alg\":\"\"}",
                "{\"alg\":null}",
                "{\"alg\":5}",
                "{\"alg\":[\"RS256\"]}",
                "{\"ALG\":\"RS256\"}"
            })
    void refusesATokenWithoutAnAlgorithm(String header) {
        assertEquals(Reason.NOT_SIGNED, failure(Tokens.jwt(header, CLAIMS)).reason());
    }

    @Test
    void refusesATokenWithoutASignature() {
        String start = encode(HEADER) + "." + encode(CLAIMS) + ".";

        assertEquals(Reason.NOT_SIGNED, failure(start).reason());
        assertEquals(Reason.NOT_SIGNED, failure(start + "A").reason());
        assertEquals(Reason.NOT_SIGNED, failure(start + "AAAAA").reason());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{}",
                "{\"aud\":null}",
                "{\"aud\":[]}",
                "{\"aud\":5}",
                "{\"aud\":{\"pia.example.org\":1}}",
                "{\"aud\":[\"pia.example.org\",5]}",
                "{\"aud\":[[\"pia.example.org\"]]}",
                "{\"AUD\":\"pia.example.org\"}"
            })
    void refusesATokenWithoutAnAudience(String claims) {
        TokenFailure failure = failure(Tokens.jwt(HEADER, claims));

        assertEquals(Reason.NO_AUDIENCE, failure.reason());
        assertEquals("expected \"pia.example.org\"", failure.detail());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "PIA.example.org",
                "https://pia.example.org",
                "pia.example.org/",
                "pia.example.org ",
                "pia.example",
                "pia.example.org.evil.example"
            })
    void refusesEveryOtherAudience(String audience) {
        assertEquals(Reason.OTHER_AUDIENCE, failure(Tokens.token(audience)).reason());
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "one           | \"one\"",
                "one,two,three | \"one\", \"two\", \"three\"",
                "a,b,c,d,e     | \"a\", \"b\", \"c\" and 2 more",
                "::error::x    | \":\\u003Aerror:\\u003Ax\""
            })
    void showsThreeAudiencesAtMostAndCleansThem(String audiences, String shown) {
        TokenFailure failure = failure(Tokens.token(audiences.split(",")));

        assertEquals("expected \"pia.example.org\", but the token names " + shown, failure.detail());
    }
}
