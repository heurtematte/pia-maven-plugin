package org.eclipse.csi.pia.identity;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.eclipse.csi.pia.identity.TokenFailure.Reason;
import org.eclipse.csi.pia.json.Json;
import org.eclipse.csi.pia.json.JsonProblem;
import org.eclipse.csi.pia.text.Text;
import org.eclipse.csi.pia.transport.Address;
import org.eclipse.csi.pia.transport.Answer;
import org.eclipse.csi.pia.transport.Answer.Failure;
import org.eclipse.csi.pia.transport.Attempts;
import org.eclipse.csi.pia.transport.Transport;

/**
 * Requests a token from the CI platform, through the interface that GitHub documents. Other platforms offer the same one.
 *
 * @see <a href="https://docs.github.com/en/actions/reference/security/oidc">OpenID Connect reference of GitHub</a>
 */
final class TokenRequest extends TokenSource {
    private static final String ADDRESS = "ACTIONS_ID_TOKEN_REQUEST_URL";
    private static final String CREDENTIAL = "ACTIONS_ID_TOKEN_REQUEST_TOKEN";

    private static final Set<Integer> BUSY = Set.of(429, 500, 502, 503, 504);

    private final Map<String, String> environment;
    private final Transport transport;
    private final boolean allowHttpOnLoopback;

    private TokenRequest(Map<String, String> environment, Transport transport, boolean allowHttpOnLoopback) {
        this.environment = environment;
        this.transport = transport;
        this.allowHttpOnLoopback = allowHttpOnLoopback;
    }

    /** Looks only whether both variables have a value. Some platforms set them without a value if the job has no right. */
    static Optional<TokenSource> offered(
            Map<String, String> environment, Transport transport, boolean allowHttpOnLoopback) {
        return environment.getOrDefault(ADDRESS, "").isBlank()
                        || environment.getOrDefault(CREDENTIAL, "").isBlank()
                ? Optional.empty()
                : Optional.of(new TokenRequest(environment, transport, allowHttpOnLoopback));
    }

    @Override
    public String description() {
        return "requested from the CI platform, a new one for each SBOM";
    }

    @Override
    public boolean ignoresTheDefaultVariable() {
        return !environment.getOrDefault(DEFAULT_VARIABLE, "").isBlank();
    }

    @Override
    public IdentityToken obtain(String audience) throws TokenFailure {
        String base = environment.get(ADDRESS);
        String address = base + (base.contains("?") ? "&" : "?") + "audience="
                + URLEncoder.encode(audience, StandardCharsets.UTF_8).replace("+", "%20");
        String problem = Address.problem(address, allowHttpOnLoopback, true);
        if (!problem.isEmpty()) {
            throw new TokenFailure(Reason.SERVICE_ADDRESS, "the variable " + ADDRESS, problem);
        }
        String credential = environment.get(CREDENTIAL);
        // The JDK would repeat the credential in its message.
        if (!credential.chars().allMatch(character -> character >= ' ' && character <= '~')) {
            throw new TokenFailure(Reason.CREDENTIAL, "the variable " + CREDENTIAL, "");
        }
        URI service = URI.create(address);
        Map<String, String> headers = Map.of("Authorization", "Bearer " + credential, "Accept", "application/json");
        String source = "the token service " + service.getHost();
        return TokenCheck.check(
                value(transport.get(service, headers, TokenRequest::canBeRepeated), source, proxy(service)),
                source,
                audience);
    }

    @Override
    public Optional<URI> service() {
        String address = environment.get(ADDRESS);
        return Address.problem(address, allowHttpOnLoopback, true).isEmpty()
                ? Optional.of(URI.create(address))
                : Optional.empty();
    }

    private String proxy(URI service) {
        return transport
                .proxy(service)
                .map(proxy -> Text.name(proxy.toString()))
                .orElse("");
    }

    private static boolean canBeRepeated(Answer answer) {
        return switch (answer.failure()) {
            case NONE -> answer.bodyRequested() && BUSY.contains(answer.status());
            case NO_CONNECTION, CONNECT_LIMIT, LOST, ANSWER_LIMIT -> true;
            case NOT_VERIFIED, INTERRUPTED -> false;
        };
    }

    private static String value(Attempts attempts, String source, String proxy) throws TokenFailure {
        Answer answer = attempts.last();
        String status = "status " + answer.status();
        if (answer.failure() == Failure.NOT_VERIFIED) {
            throw new TokenFailure(Reason.SERVICE_NOT_VERIFIED, source, "");
        }
        if (answer.failure() == Failure.INTERRUPTED) {
            throw new TokenFailure(Reason.INTERRUPTED, source, "");
        }
        if (canBeRepeated(answer)) {
            String last = answer.failure() == Failure.NONE
                    ? status
                    : answer.bodyRequested() ? "no complete answer" : "no connection";
            throw new TokenFailure(Reason.SERVICE_FAILED, source, last + " after " + attempts.number() + " attempts");
        }
        if (answer.proxyRefusal().isPresent()) {
            throw new TokenFailure(source, proxy, status, answer.proxyRefusal().get());
        }
        if (answer.status() >= 300 && answer.status() < 400) {
            throw new TokenFailure(Reason.REDIRECT, source, status);
        }
        if (answer.status() == 401 || answer.status() == 403) {
            throw new TokenFailure(Reason.REFUSED, source, status);
        }
        if (answer.status() == 200 && !answer.cut()) {
            try {
                if (Json.object(answer.body()).get("value") instanceof String token && !token.isBlank()) {
                    return token;
                }
            } catch (JsonProblem e) {
                // The message must not say more about the answer, because it can contain a secret.
            }
        }
        throw new TokenFailure(Reason.NO_TOKEN_IN_ANSWER, source, status);
    }
}
