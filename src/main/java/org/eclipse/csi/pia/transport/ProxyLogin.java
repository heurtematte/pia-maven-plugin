package org.eclipse.csi.pia.transport;

import java.net.http.HttpRequest.BodyPublishers;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.eclipse.csi.pia.transport.ProxyRefusal.Reason;

/**
 * Decides whether a proxy gets the login from Maven's settings. The plugin supports only the method Basic, which sends
 * the password in readable form.
 */
public final class ProxyLogin {
    /** The JDK forbids these methods for a connection with HTTPS. Its default is {@code Basic}. */
    static final String PROPERTY = "jdk.http.auth.tunneling.disabledSchemes";

    private static final String BASIC = "Basic";

    /**
     * A word that stands alone, or that has a blank and something other than an equals sign behind it. Every other part
     * of the header is a parameter.
     */
    private static final Pattern METHOD =
            Pattern.compile("([!#$%&'*+.^_`|~0-9A-Za-z-]++)(?:\\s++[^=].*)?", Pattern.DOTALL);

    private ProxyLogin() {}

    /**
     * Allows the method Basic for all calls of this Java process, if Maven names a user for one of the proxies and
     * nobody has set the property. The JDK reads the property only once, with the first body of a request. So this has
     * to come before the first call, and the property can be removed at once.
     *
     * @param proxies the proxies that the publication may use
     */
    public static void allowBasic(Collection<ProxySetting> proxies) {
        if (System.getProperty(PROPERTY) != null
                || proxies.stream().allMatch(proxy -> proxy.user().isEmpty())) {
            return;
        }
        System.setProperty(PROPERTY, "");
        try {
            BodyPublishers.ofString("");
        } finally {
            System.clearProperty(PROPERTY);
        }
    }

    /**
     * Applies the rules to the answer of a proxy that asks for a login.
     *
     * @param headers the values of all headers {@code Proxy-Authenticate}
     * @param proxy the proxy
     * @param sent whether the request has already contained the login
     * @return nothing if the plugin may send the login now, otherwise why it stops
     */
    static Optional<ProxyRefusal> refusal(List<String> headers, ProxySetting proxy, boolean sent) {
        List<String> methods = methods(headers);
        String property = System.getProperty(PROPERTY);
        boolean hasUser = !proxy.user().isEmpty();
        Optional<Reason> reason;
        if (sent) {
            reason = Optional.of(Reason.NOT_ACCEPTED);
        } else if (!contains(methods.stream(), BASIC)) {
            reason = Optional.of(Reason.NOT_BASIC);
        } else if (!hasUser) {
            reason = Optional.of(Reason.NO_USER);
        } else if (property != null && contains(Stream.of(property.split(",")).map(String::strip), BASIC)) {
            reason = Optional.of(Reason.FORBIDDEN);
        } else if (property == null && offersSaferMethod(methods)) {
            reason = Optional.of(Reason.SAFER_METHOD);
        } else {
            reason = Optional.empty();
        }
        return reason.map(why -> new ProxyRefusal(methods, why, hasUser, property != null));
    }

    static boolean offersSaferMethod(List<String> methods) {
        return contains(methods.stream(), "Digest") || contains(methods.stream(), "NTLM");
    }

    private static boolean contains(Stream<String> names, String wanted) {
        return names.anyMatch(wanted::equalsIgnoreCase);
    }

    /** The header for a login, encoded as Maven itself does it. */
    static String header(ProxySetting proxy) {
        byte[] login = (proxy.user() + ":" + proxy.password()).getBytes(StandardCharsets.ISO_8859_1);
        return BASIC + " " + Base64.getEncoder().encodeToString(login);
    }

    /** Reads all methods. Only a comma outside of quotes separates two parts of a header (RFC 9110, section 11.6.1). */
    static List<String> methods(List<String> headers) {
        List<String> methods = new ArrayList<>();
        for (String header : headers) {
            int start = 0;
            boolean quoted = false;
            for (int i = 0; i < header.length(); i++) {
                char character = header.charAt(i);
                if (quoted && character == '\\') {
                    i++; // The next character has no meaning of its own.
                } else if (character == '"') {
                    quoted = !quoted;
                } else if (character == ',' && !quoted) {
                    add(header.substring(start, i), methods);
                    start = i + 1;
                }
            }
            add(header.substring(start), methods);
        }
        return List.copyOf(methods);
    }

    private static void add(String part, List<String> methods) {
        Matcher method = METHOD.matcher(part.strip());
        if (method.matches() && !contains(methods.stream(), method.group(1))) {
            methods.add(method.group(1));
        }
    }
}
