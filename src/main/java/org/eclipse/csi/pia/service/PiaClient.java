package org.eclipse.csi.pia.service;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.eclipse.csi.pia.identity.IdentityToken;
import org.eclipse.csi.pia.json.Json;
import org.eclipse.csi.pia.json.JsonProblem;
import org.eclipse.csi.pia.service.Outcome.Category;
import org.eclipse.csi.pia.service.Outcome.ProxyLoginMissing;
import org.eclipse.csi.pia.service.Outcome.Result;
import org.eclipse.csi.pia.text.Text;
import org.eclipse.csi.pia.transport.Address;
import org.eclipse.csi.pia.transport.Answer;
import org.eclipse.csi.pia.transport.Answer.Failure;
import org.eclipse.csi.pia.transport.Attempts;
import org.eclipse.csi.pia.transport.NetworkTrace;
import org.eclipse.csi.pia.transport.Transport;

/** Calls the services of one PIA installation. */
public final class PiaClient {
    private static final Pattern REQUEST_ID_OF_PIA = Pattern.compile("[0-9a-f]{16}");
    private static final String HIDDEN = "not shown, because it repeats a part of the token";

    private final String endpoint;
    private final Transport transport;

    /**
     * Creates a client for an installation.
     *
     * @param endpoint a base address without a {@linkplain #endpointProblem problem}
     * @param transport opens the connections
     */
    public PiaClient(String endpoint, Transport transport) {
        this.endpoint = withoutSlash(endpoint);
        this.transport = transport;
    }

    /**
     * Checks the option {@code endpoint}.
     *
     * @param endpoint the value of the option
     * @param allowHttpOnLoopback whether an address of this machine may do without encryption
     * @param path the path of the service that the client will add
     * @return what is wrong with the address, or an empty text
     */
    public static String endpointProblem(String endpoint, boolean allowHttpOnLoopback, String path) {
        String problem = Address.problem(endpoint, allowHttpOnLoopback, false);
        int start = endpoint.indexOf(path);
        return !problem.isEmpty() || start < 0
                ? problem
                : "it already contains the path of the service, which the plugin adds itself. Use "
                        + Text.name(withoutSlash(endpoint.substring(0, start)));
    }

    /**
     * Looks for traces of the JDK that would print the token.
     *
     * @return the names of the Java properties that have to be removed or changed
     */
    public static List<String> tracesWithTheToken() {
        return NetworkTrace.printing();
    }

    private static String withoutSlash(String address) {
        return address.replaceFirst("/+$", "");
    }

    /**
     * Calls a service. The client repeats the call only if there was no connection, and then with the same token.
     * Afterwards, the token is forgotten.
     *
     * @param token a token that no server has received yet
     * @param service the service, with what it sends
     * @return the outcome
     */
    public Outcome send(IdentityToken token, PiaService service) {
        try {
            URI address = URI.create(endpoint + service.path());
            Map<String, String> headers = Map.of(
                    "Authorization", "Bearer " + token.value(),
                    "Content-Type", "application/json",
                    "Accept", "application/json");
            Attempts attempts = transport.post(address, headers, service::body, PiaClient::hadNoConnection);
            Answer answer = attempts.last();
            return answer.failure() == Failure.NONE && answer.bodyRequested()
                    ? answered(answer, service, attempts.number(), token.value())
                    : notAnswered(answer, attempts.number(), proxy(address));
        } finally {
            token.forget();
        }
    }

    private static boolean hadNoConnection(Answer answer) {
        return !answer.bodyRequested()
                && (answer.failure() == Failure.NO_CONNECTION || answer.failure() == Failure.CONNECT_LIMIT);
    }

    private String proxy(URI address) {
        return transport
                .proxy(address)
                .map(proxy -> Text.name(proxy.toString()))
                .orElse("");
    }

    /** There is no complete answer of a server behind the connection. A status then comes from the proxy. */
    private static Outcome notAnswered(Answer answer, int attempts, String proxy) {
        String failure = switch (answer.failure()) {
            case NONE -> "the proxy asks for a login";
            case NO_CONNECTION -> "there was no connection";
            case CONNECT_LIMIT -> "there was no connection within the time limit";
            case NOT_VERIFIED -> "the identity of the server cannot be verified";
            case LOST -> "the connection was lost before the answer was complete";
            case ANSWER_LIMIT -> "there was no complete answer within the time limit";
            case INTERRUPTED -> "the build was stopped";
        };
        return new Outcome(
                Category.TRANSPORT_ERROR,
                answer.bodyRequested() ? Result.UNKNOWN : Result.NOT_PUBLISHED,
                answer.status(),
                "",
                false,
                "",
                "",
                "",
                false,
                failure,
                answer.failure() == Failure.NOT_VERIFIED,
                attempts,
                answer.bodyRequested() ? "" : proxy,
                answer.proxyRefusal()
                        .map(refusal -> new ProxyLoginMissing(refusal.explanation(Text::name), refusal.correction())));
    }

    /** Only the status decides, and for a 200 also the documented body. No wording does. */
    private static Outcome answered(Answer answer, PiaService service, int attempts, String token) {
        int status = answer.status();
        Optional<String> accepted = status == 200 && !answer.cut() ? service.accepted(answer.body()) : Optional.empty();
        Category category = accepted.isPresent() ? Category.SUCCESS : category(status);
        Result result = switch (category) {
            case SUCCESS -> Result.ACCEPTED;
            case SERVER_ERROR, UNEXPECTED_ANSWER, TRANSPORT_ERROR -> Result.UNKNOWN;
            default -> Result.NOT_PUBLISHED;
        };
        Map<String, Object> members = members(answer.body());
        // PIA has refused the request itself if it lists the wrong fields. The service behind it was not called.
        boolean refusedByPia = status == 422 && members.get("detail") instanceof List<?>;
        String requestId = shown(answer.requestId(), token, Text::name);
        return new Outcome(
                category,
                result,
                status,
                requestId,
                REQUEST_ID_OF_PIA.matcher(answer.requestId()).matches(),
                shown(accepted.orElse(""), token, Text::explanation),
                accepted.isPresent() ? "" : shown(explanation(answer.body(), members), token, Text::explanation),
                category == Category.REDIRECT ? shown(answer.location(), token, Text::explanation) : "",
                status >= 400 && status < 600 && !refusedByPia,
                "",
                false,
                attempts,
                "",
                Optional.empty());
    }

    private static Category category(int status) {
        if (status == 401) {
            return Category.AUTHENTICATION_OR_AUTHORIZATION;
        }
        if (status == 422) {
            return Category.INVALID_REQUEST;
        }
        return switch (status / 100) {
            case 3 -> Category.REDIRECT;
            case 4 -> Category.REFUSAL;
            case 5 -> Category.SERVER_ERROR;
            default -> Category.UNEXPECTED_ANSWER;
        };
    }

    /** Cleans a text of the server. A server could repeat the token anywhere. */
    private static String shown(String text, String token, UnaryOperator<String> clean) {
        if (text.isEmpty()) {
            return "";
        }
        return Text.withoutSecret(text, token).isEmpty() ? HIDDEN : clean.apply(text);
    }

    private static Map<String, Object> members(byte[] body) {
        try {
            return Json.object(body);
        } catch (JsonProblem e) {
            return Map.of();
        }
    }

    private static String explanation(byte[] body, Map<String, Object> members) {
        Object detail = members.get("detail");
        String text;
        if (detail instanceof String words) {
            text = members.get("errors") instanceof List<?> errors ? words + " " + joined(errors) : words;
        } else if (detail instanceof List<?> entries) {
            text = joined(entries.stream().map(PiaClient::entry).toList());
        } else {
            text = new String(body, StandardCharsets.UTF_8);
        }
        return text.strip();
    }

    /** One field that PIA refuses. */
    private static Object entry(Object entry) {
        return entry instanceof Map<?, ?> field
                        && field.get("loc") instanceof List<?> place
                        && field.get("msg") instanceof String message
                ? place.stream().map(String::valueOf).collect(Collectors.joining(".")) + ": " + message
                : entry;
    }

    private static String joined(List<?> parts) {
        return parts.stream().map(String::valueOf).collect(Collectors.joining("; "));
    }
}
