package org.eclipse.csi.pia.identity;

import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.eclipse.csi.pia.identity.TokenFailure.Reason;
import org.eclipse.csi.pia.transport.Transport;

/** One way to obtain an identity token. The plugin uses exactly one, and never tries a second one. */
public abstract class TokenSource {
    /** The variable that the plugin reads if nothing else is configured and the platform offers no request. */
    public static final String DEFAULT_VARIABLE = "PIA_ID_TOKEN";

    private static final Pattern FORM = Pattern.compile("request|env:[A-Za-z_][A-Za-z0-9_]*|file:.*\\S.*");

    /** The interfaces for a request, in the order in which the plugin looks for them. A new one is one more entry. */
    private static final List<RequestInterface> INTERFACES = List.of(TokenRequest::offered);

    /** Finds out whether the CI platform offers this interface to the job, without a request. */
    interface RequestInterface {
        Optional<TokenSource> find(Map<String, String> environment, Transport transport, boolean allowHttpOnLoopback);
    }

    TokenSource() {}

    /**
     * Checks the form of the option {@code tokenSource}.
     *
     * @param option the value of the option
     * @return whether it names a way. If not, a message must not show it, because it can be a secret
     */
    public static boolean isValid(String option) {
        return FORM.matcher(option).matches();
    }

    /**
     * Looks for a token in a value that names something, such as an audience.
     *
     * @param value the value of an option
     * @return whether a token is anywhere in it. A message must then not show any part of the value
     */
    public static boolean containsToken(String value) {
        return TokenCheck.isInside(value);
    }

    /**
     * Chooses the way. This neither reads nor requests a token.
     *
     * @param option a {@linkplain #isValid valid} value of the option {@code tokenSource}, or nothing if it is not set
     * @param environment the environment variables of the job
     * @param folder the folder at which a relative path starts
     * @param transport calls the token service
     * @param allowHttpOnLoopback whether a token service on this machine may do without encryption
     * @return the way
     */
    public static TokenSource choose(
            Optional<String> option,
            Map<String, String> environment,
            Path folder,
            Transport transport,
            boolean allowHttpOnLoopback) {
        String way = option.orElse("");
        if (way.startsWith("env:")) {
            return new VariableToken(environment, way.substring("env:".length()), Reason.NO_VARIABLE);
        }
        if (way.startsWith("file:")) {
            return new FileToken(folder, way.substring("file:".length()));
        }
        return INTERFACES.stream()
                .flatMap(one -> one.find(environment, transport, allowHttpOnLoopback).stream())
                .findFirst()
                .orElseGet(() -> way.isEmpty()
                        ? new VariableToken(environment, DEFAULT_VARIABLE, Reason.NO_WAY)
                        : new NoRequest());
    }

    /**
     * Describes the way for the overview.
     *
     * @return the end of a sentence about the token
     */
    public abstract String description();

    /**
     * Tells whether the default variable holds a token that this way does not use. This looks into the variable, so a
     * dry run must not ask.
     *
     * @return whether the publication has to say so
     */
    public boolean ignoresTheDefaultVariable() {
        return false;
    }

    /**
     * Names the server that this way calls, so that its proxy can be prepared.
     *
     * @return the address of the token service, or nothing if there is no usable one
     */
    public Optional<URI> service() {
        return Optional.empty();
    }

    /**
     * Obtains a new token and checks it.
     *
     * @param audience the configured audience
     * @return a token for one SBOM
     * @throws TokenFailure if there is no token to send
     */
    public abstract IdentityToken obtain(String audience) throws TokenFailure;

    /** The configuration asks for a request that the platform does not offer to this job. */
    private static final class NoRequest extends TokenSource {
        @Override
        public String description() {
            return "requested from the CI platform, but this job may not request a token";
        }

        @Override
        public IdentityToken obtain(String audience) throws TokenFailure {
            throw new TokenFailure(Reason.NO_RIGHT, "a request to the CI platform", "");
        }
    }
}
