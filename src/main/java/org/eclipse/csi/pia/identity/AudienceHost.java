package org.eclipse.csi.pia.identity;

import java.net.IDN;
import java.net.URI;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Compares an audience with the host of the configured address, which is also the audience if nobody has set one. */
public final class AudienceHost {
    /** An audience with a protocol, or the beginning of any other one, each up to its port. */
    private static final Pattern WITH_PROTOCOL =
            Pattern.compile("(?i)(?:https?:)?//(\\[[^]]*]|[^/?#:]*).*", Pattern.DOTALL);

    private static final Pattern WITHOUT_PROTOCOL =
            Pattern.compile("(\\[[0-9A-Fa-f:.]+]|[^/?#:]+)(?::\\d*)?(?:[/?#].*)?", Pattern.DOTALL);

    /** Such as {@code 2001:db8::7}, which no port can follow. */
    private static final Pattern BARE_IPV6 = Pattern.compile(
            "([0-9A-Fa-f:.]*::[0-9A-Fa-f:.]*|(?:[0-9A-Fa-f]{1,4}:){7}[0-9A-Fa-f]{1,4})(?:[/?#].*)?", Pattern.DOTALL);

    private static final Pattern HOST = Pattern.compile(
            "(?i)localhost|\\[.*]|\\d{1,3}(?:\\.\\d{1,3}){3}|(?:[\\p{L}\\p{M}\\p{N}_-]+\\.)+(?!\\d+\\.?$)[\\p{L}\\p{M}\\p{N}_-]+\\.?");

    private AudienceHost() {}

    /**
     * Gives the audience for an address without an audience of its own.
     *
     * @param address the configured address of PIA, already checked
     * @return the host in lower case, without the port and a dot at the end
     */
    public static String of(String address) {
        return comparable(URI.create(address).getHost());
    }

    /**
     * Compares the host in an audience with that of the address. The result is only good for a warning.
     *
     * @param audience the configured audience, which may be any text
     * @param address the configured address of PIA, already checked
     * @return the other host, or an empty text if the audience names the same host or none
     */
    public static String other(String audience, String address) {
        String host = find(audience);
        return host.isEmpty() || comparable(host).equals(of(address)) ? "" : host;
    }

    private static String find(String audience) {
        Matcher bare = BARE_IPV6.matcher(audience);
        if (bare.matches()) {
            return "[" + bare.group(1) + "]";
        }
        Matcher address = WITH_PROTOCOL.matcher(audience);
        if (address.matches()) {
            return address.group(1);
        }
        Matcher name = WITHOUT_PROTOCOL.matcher(audience);
        return name.matches() && HOST.matcher(name.group(1)).matches() ? name.group(1) : "";
    }

    private static String comparable(String host) {
        String ascii;
        try {
            ascii = IDN.toASCII(host);
        } catch (IllegalArgumentException e) {
            ascii = host;
        }
        return ascii.replaceFirst("\\.$", "").toLowerCase(Locale.ROOT);
    }
}
