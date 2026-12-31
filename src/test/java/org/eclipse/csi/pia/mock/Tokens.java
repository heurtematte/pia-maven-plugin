package org.eclipse.csi.pia.mock;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.stream.Collectors;

/**
 * Throwaway identity tokens for the tests. Their signature consists of random bytes, so only the mock accepts them. No
 * two tokens are the same, so a test can recognize each one.
 */
public final class Tokens {
    /** The workload that the mock knows. It refuses the token of every other one. */
    public static final String KNOWN_WORKLOAD = "known";

    private static final SecureRandom RANDOM = new SecureRandom();

    private Tokens() {}

    /** A token that is valid for ten minutes, for one audience or for a list of them. */
    public static String token(String... audiences) {
        return token(KNOWN_WORKLOAD, Instant.now().plus(Duration.ofMinutes(10)), audiences);
    }

    public static String token(String workload, Instant expires, String... audiences) {
        String all = Arrays.stream(audiences).map(name -> "\"" + name + "\"").collect(Collectors.joining(","));
        return jwt(
                "{\"alg\":\"RS256\",\"typ\":\"JWT\"}",
                "{\"aud\":" + (audiences.length == 1 ? all : "[" + all + "]")
                        + ",\"exp\":" + expires.getEpochSecond()
                        + ",\"sub\":\"" + workload + "\""
                        + ",\"jti\":\"" + random(12) + "\"}");
    }

    /** Three parts as in a signed token, with any content in the first two. */
    public static String jwt(String header, String payload) {
        return encode(header.getBytes(StandardCharsets.UTF_8))
                + "." + encode(payload.getBytes(StandardCharsets.UTF_8))
                + "." + random(64);
    }

    private static String random(int length) {
        byte[] bytes = new byte[length];
        RANDOM.nextBytes(bytes);
        return encode(bytes);
    }

    private static String encode(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
