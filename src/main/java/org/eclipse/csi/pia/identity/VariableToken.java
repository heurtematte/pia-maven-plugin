package org.eclipse.csi.pia.identity;

import java.util.Map;
import org.eclipse.csi.pia.identity.TokenFailure.Reason;

/** Takes the token from an environment variable. */
final class VariableToken extends TokenSource {
    private final Map<String, String> environment;
    private final String name;
    private final Reason ifMissing;

    VariableToken(Map<String, String> environment, String name, Reason ifMissing) {
        this.environment = environment;
        this.name = name;
        this.ifMissing = ifMissing;
    }

    @Override
    public String description() {
        return "read from the environment variable " + name;
    }

    @Override
    public IdentityToken obtain(String audience) throws TokenFailure {
        String source = "the environment variable " + name;
        String value = environment.getOrDefault(name, "");
        if (value.isBlank()) {
            throw new TokenFailure(ifMissing, source, "");
        }
        return TokenCheck.check(value, source, audience);
    }
}
