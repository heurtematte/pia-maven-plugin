package org.eclipse.csi.pia.transport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import javax.net.ssl.SSLContext;
import org.eclipse.csi.pia.mock.MockPia;
import org.eclipse.csi.pia.transport.Answer.Failure;
import org.junit.jupiter.api.Test;

/**
 * SEC-016a: the Java property {@code jdk.internal.httpclient.disableHostnameVerification}, which {@code pom.xml} sets for
 * all unit tests, does not weaken the plugin.
 */
class HostNameCheckTest {
    private static final Duration LIMIT = Duration.ofSeconds(10);

    @Test
    void refusesATrustedCertificateForAnotherHost() throws Exception {
        MockPia mock = MockPia.shared();
        MockPia.Part part = mock.part("host-name");
        URI wrong = URI.create("https://127.0.0.1:" + mock.tlsPort() + "/host-name/v1/upload/sbom");
        URI right = URI.create("https://pia.example.org/host-name/v1/upload/sbom");
        ProxySetting proxy = new ProxySetting("127.0.0.1", mock.proxyPort(), "", "");
        Transport transport =
                new Transport(LIMIT, LIMIT, address -> address.equals(right) ? Optional.of(proxy) : Optional.empty());
        SSLContext before = SSLContext.getDefault();
        SSLContext.setDefault(mock.tls().clientContext());
        try {
            HttpClient.newHttpClient()
                    .send(
                            HttpRequest.newBuilder(wrong)
                                    .POST(BodyPublishers.ofString("{}"))
                                    .build(),
                            BodyHandlers.discarding());
            assertEquals(1, part.begunUploads(), "an ordinary client has to reach the wrong server");

            Answer reached = mock.tls().whileTrusted(() -> post(transport, right));
            assertEquals(Failure.NONE, reached.failure());
            assertEquals(2, part.begunUploads(), "only the name may be the reason for a refusal");

            Answer refused = mock.tls().whileTrusted(() -> post(transport, wrong));
            assertEquals(Failure.NOT_VERIFIED, refused.failure());
            assertFalse(refused.bodyRequested());
            assertEquals(2, part.begunUploads());
        } finally {
            SSLContext.setDefault(before);
        }
    }

    private static Answer post(Transport transport, URI address) {
        return transport
                .post(address, Map.of(), () -> BodyPublishers.ofString("{}"), answer -> false)
                .last();
    }
}
