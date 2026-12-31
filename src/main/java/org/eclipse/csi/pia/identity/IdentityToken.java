package org.eclipse.csi.pia.identity;

import java.util.List;

/**
 * An identity token that has passed the check. Only {@link TokenCheck} creates one, so the code that calls PIA cannot
 * send another value by mistake.
 */
public final class IdentityToken {
    private final String source;
    private final List<String> audiences;
    private String value;

    IdentityToken(String value, String source, List<String> audiences) {
        this.value = value;
        this.source = source;
        this.audiences = List.copyOf(audiences);
    }

    /**
     * Gives the token to the code that calls PIA, and to nobody else.
     *
     * @return the token itself
     */
    public String value() {
        if (value == null) {
            throw new IllegalStateException("The token was already used");
        }
        return value;
    }

    /** Forgets the token. The call that needed it has ended. */
    public void forget() {
        value = null;
    }

    /**
     * Names the way in which the plugin has obtained the token.
     *
     * @return the variable, the file or the host of the token service, already cleaned
     */
    public String source() {
        return source;
    }

    /**
     * Names the audiences, the only content of a token that a message may show.
     *
     * @return the audiences as the token states them. A message has to clean them
     */
    public List<String> audiences() {
        return audiences;
    }

    @Override
    public String toString() {
        return "identity token (not shown)";
    }
}
