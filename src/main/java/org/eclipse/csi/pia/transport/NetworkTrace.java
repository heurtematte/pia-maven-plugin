package org.eclipse.csi.pia.transport;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.stream.Stream;

/** Finds the traces of the JDK that would print a token. The plugin cannot switch them off, because Java reads them only once. */
public final class NetworkTrace {
    private static final String CLIENT = "jdk.httpclient.HttpClient.log";
    private static final String TLS = "javax.net.debug";

    private NetworkTrace() {}

    /**
     * Looks for traces that are switched on.
     *
     * @return the names of the Java properties that have to be removed or changed
     */
    public static List<String> printing() {
        List<String> found = new ArrayList<>();
        if (Stream.of(clientTrace().toLowerCase(Locale.ROOT).split(","))
                .map(String::strip)
                .anyMatch(value -> value.equals("headers") || value.equals("all"))) {
            found.add(CLIENT);
        }
        String tls = System.getProperty(TLS);
        if (tls != null) {
            String value = tls.toLowerCase(Locale.ROOT);
            if (value.isEmpty() || value.contains("all") || value.contains("plaintext")) {
                found.add(TLS);
            }
        }
        return found;
    }

    /** The JDK takes this value from its own file if there is no system property. */
    private static String clientTrace() {
        Properties defaults = new Properties();
        try (InputStream file =
                Files.newInputStream(Path.of(System.getProperty("java.home"), "conf", "net.properties"))) {
            defaults.load(file);
        } catch (IOException | IllegalArgumentException e) {
            // The JDK goes on without a file that it cannot read.
        }
        return System.getProperty(CLIENT, defaults.getProperty(CLIENT, ""));
    }
}
