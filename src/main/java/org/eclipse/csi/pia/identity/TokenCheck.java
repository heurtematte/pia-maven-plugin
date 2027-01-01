package org.eclipse.csi.pia.identity;

import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.eclipse.csi.pia.identity.TokenFailure.Reason;
import org.eclipse.csi.pia.json.Json;
import org.eclipse.csi.pia.json.JsonProblem;
import org.eclipse.csi.pia.text.Text;

/**
 * Finds out whether a value is a signed identity token for the right audience, before the plugin sends it anywhere. PIA
 * checks everything else, such as the signature, the issuer and the expiry.
 */
final class TokenCheck {
    /** The length of the longest value. No more is read of a file. */
    static final int LONGEST = 64 * 1024;

    private static final Pattern CHARACTERS = Pattern.compile("[A-Za-z0-9_.-]*");
    private static final Pattern BEFORE_A_DOT = Pattern.compile("([A-Za-z0-9_-]+)\\.");
    private static final int SHOWN_AUDIENCES = 3;

    private TokenCheck() {}

    /**
     * Makes the seven checks of the contract, in their order.
     *
     * @param value the value as the source has given it
     * @param source where it comes from, for a message
     * @param audience the configured audience
     * @return the token without the white space around it
     * @throws TokenFailure if the value breaks a rule
     */
    static IdentityToken check(String value, String source, String audience) throws TokenFailure {
        String token = value.strip();
        if (token.length() > LONGEST) {
            throw new TokenFailure(Reason.TOO_LONG, source, "");
        }
        if (!CHARACTERS.matcher(token).matches()) {
            throw new TokenFailure(Reason.CHARACTERS, source, "");
        }
        String[] parts = token.split("\\.", -1);
        if (parts.length == 5) {
            throw new TokenFailure(Reason.ENCRYPTED, source, "");
        }
        if (parts.length != 3) {
            throw new TokenFailure(Reason.PARTS, source, "");
        }
        Optional<Map<String, Object>> header = object(parts[0]);
        Optional<Map<String, Object>> claims = object(parts[1]);
        if (header.isEmpty() || claims.isEmpty()) {
            throw new TokenFailure(Reason.CONTENT, source, "");
        }
        if (!(header.get().get("alg") instanceof String algorithm)
                || algorithm.isEmpty()
                || algorithm.equalsIgnoreCase("none")
                || decode(parts[2]).length == 0) {
            throw new TokenFailure(Reason.NOT_SIGNED, source, "");
        }
        List<String> audiences = audiences(claims.get().get("aud"));
        if (audiences.isEmpty()) {
            throw new TokenFailure(Reason.NO_AUDIENCE, source, "expected " + Text.name(audience));
        }
        if (!audiences.contains(audience)) {
            throw new TokenFailure(
                    Reason.OTHER_AUDIENCE,
                    source,
                    "expected " + Text.name(audience) + ", but the token names " + shown(audiences));
        }
        return new IdentityToken(token, source, audiences);
    }

    private static List<String> audiences(Object claim) {
        if (claim instanceof String audience) {
            return List.of(audience);
        }
        if (claim instanceof List<?> list && list.stream().allMatch(String.class::isInstance)) {
            return list.stream().map(String.class::cast).toList();
        }
        return List.of();
    }

    private static String shown(List<String> audiences) {
        int more = audiences.size() - SHOWN_AUDIENCES;
        return audiences.stream().limit(SHOWN_AUDIENCES).map(Text::name).collect(Collectors.joining(", "))
                + (more > 0 ? " and " + more + " more" : "");
    }

    /**
     * Looks for a token at any position of a value that names something else, such as {@code file:} and a path.
     *
     * @param value the value of an option
     * @return whether a part of it in front of a dot is the beginning of a token
     */
    static boolean isInside(String value) {
        Matcher run = BEFORE_A_DOT.matcher(value);
        while (run.find()) {
            String letters = run.group(1);
            // Other letters can stand directly in front of the token.
            for (int start = 0; start < letters.length(); start++) {
                if (object(letters.substring(start))
                        .filter(found -> !found.isEmpty())
                        .isPresent()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static Optional<Map<String, Object>> object(String part) {
        try {
            return Optional.of(Json.object(decode(part)));
        } catch (JsonProblem e) {
            return Optional.empty();
        }
    }

    /** Returns nothing for a text that is not Base64. */
    private static byte[] decode(String part) {
        try {
            return Base64.getUrlDecoder().decode(part);
        } catch (IllegalArgumentException e) {
            return new byte[0];
        }
    }
}
