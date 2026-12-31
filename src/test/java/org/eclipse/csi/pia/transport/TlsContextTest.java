package org.eclipse.csi.pia.transport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedTrustManager;
import org.eclipse.csi.pia.mock.MockPia;
import org.eclipse.csi.pia.transport.Answer.Failure;
import org.junit.jupiter.api.Test;

/** SEC-016b: another plugin of the same build that replaces the default TLS context does not weaken this one. */
class TlsContextTest {
    @Test
    void usesNoContextThatAnotherPluginHasReplaced() throws Exception {
        MockPia mock = MockPia.shared();
        MockPia.Part part = mock.part("tls-context");
        // The right name, and only its authority is unknown.
        URI address = URI.create("https://pia.example.org/tls-context/v1/upload/sbom");
        SSLContext before = SSLContext.getDefault();
        SSLContext careless = SSLContext.getInstance("TLS");
        careless.init(null, new TrustManager[] {new AcceptsEverything()}, null);
        SSLContext.setDefault(careless);
        try {
            HttpClient.newBuilder()
                    .proxy(ProxySelector.of(new InetSocketAddress("127.0.0.1", mock.proxyPort())))
                    .build()
                    .send(
                            HttpRequest.newBuilder(address)
                                    .POST(BodyPublishers.ofString("{}"))
                                    .build(),
                            BodyHandlers.discarding());
            assertEquals(1, part.begunUploads(), "an ordinary client has to reach this server");

            Transport transport = new Transport(
                    Duration.ofSeconds(10),
                    Duration.ofSeconds(10),
                    any -> Optional.of(new ProxySetting("127.0.0.1", mock.proxyPort(), "", "")));
            Answer refused = transport
                    .post(address, Map.of(), () -> BodyPublishers.ofString("{}"), answer -> false)
                    .last();
            assertEquals(Failure.NOT_VERIFIED, refused.failure());
            assertFalse(refused.bodyRequested());
            assertEquals(1, part.begunUploads());
        } finally {
            SSLContext.setDefault(before);
        }
    }

    private static final class AcceptsEverything extends X509ExtendedTrustManager {
        @Override
        public void checkClientTrusted(X509Certificate[] chain, String type) {}

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String type) {}

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String type, Socket socket) {}

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String type, Socket socket) {}

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String type, SSLEngine engine) {}

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String type, SSLEngine engine) {}

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return new X509Certificate[0];
        }
    }
}
