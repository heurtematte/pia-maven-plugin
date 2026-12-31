package org.eclipse.csi.pia.transport;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.regex.Pattern;

/** The rules for an address to which the plugin sends a token or the credential of a CI platform. */
public final class Address {
    private static final String BYTE = "(?:25[0-5]|2[0-4]\\d|1?\\d?\\d)";
    private static final Pattern LOOPBACK =
            Pattern.compile("(?i)localhost|127(?:\\." + BYTE + "){3}|\\[::1]|\\[0:0:0:0:0:0:0:1]");

    private Address() {}

    /**
     * Checks an address before the plugin uses it.
     *
     * @param address the address as somebody has written it
     * @param allowHttpOnLoopback whether an address of this machine may do without encryption
     * @param allowQuery whether the address may contain parameters
     * @return what is wrong with the address, or an empty text. A user name or a password in it is not repeated
     */
    public static String problem(String address, boolean allowHttpOnLoopback, boolean allowQuery) {
        URI uri;
        try {
            uri = new URI(address);
        } catch (URISyntaxException e) {
            // The message of the exception repeats the address.
            return "it is not a valid address";
        }
        String authority = uri.getRawAuthority();
        if (authority != null && authority.contains("@")) {
            return "it contains a user name or a password, which must not be there";
        }
        boolean https = "https".equalsIgnoreCase(uri.getScheme());
        if (!https && !"http".equalsIgnoreCase(uri.getScheme())) {
            return "it has to begin with https://";
        }
        // Such as a name with an underscore, or 256.0.0.1.
        if (uri.getHost() == null) {
            return "it has no usable host name"
                    + (isAscii(address)
                            ? ""
                            : ". Write an international name in its ASCII form, which begins with xn--");
        }
        if (uri.getPort() == 0 || uri.getPort() > 65_535 || authority.endsWith(":")) {
            return "its port is not between 1 and 65535";
        }
        if (!https && !isLoopback(uri)) {
            return "it has to begin with https://, because the token must not be sent without encryption";
        }
        if (!https && !allowHttpOnLoopback) {
            return "it has to begin with https://. For a test with a server on the same machine, the option"
                    + " allowHttpOnLoopback allows http://";
        }
        if (uri.getRawQuery() != null && !allowQuery) {
            return "it contains a query";
        }
        if (uri.getRawFragment() != null) {
            return "it contains a fragment";
        }
        return isAscii(address) ? "" : "it contains characters that have to be percent-encoded";
    }

    private static boolean isAscii(String text) {
        return text.chars().allMatch(character -> character < 128);
    }

    /**
     * Tells whether an address belongs to this machine.
     *
     * @param address a usable address
     * @return whether its host is {@code localhost}, {@code ::1} or a number that begins with 127
     */
    static boolean isLoopback(URI address) {
        return LOOPBACK.matcher(address.getHost()).matches();
    }
}
