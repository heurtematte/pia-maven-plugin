package org.eclipse.csi.pia.mock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The two ports of the mock for the cases that need a server with a name: contracts/pia-sbom-upload.md, "Mock PIA of
 * the tests". The test writes every byte itself, so that no client decides what the ports receive.
 */
class MockProxyTest {
    private MockPia mock;
    private String name;
    private String host;
    private MockProxy.Host proxied;

    @BeforeEach
    void startMock(TestInfo test) throws IOException {
        mock = MockPia.shared();
        name = "proxy-" + test.getTestMethod().orElseThrow().getName().toLowerCase();
        host = name + ".pia.example.org";
        mock.part(name).reset();
        proxied = mock.proxy().host(name);
        proxied.reset();
    }

    @Test
    void givesTheSameAnswersOverHttps() throws Exception {
        try (Socket tunnel = tunnel(host);
                SSLSocket secure = secure(tunnel, mock.tls().clientContext(), host)) {
            String answer = exchange(
                    secure,
                    "GET /" + name + "/token?audience=a HTTP/1.1\r\nHost: " + host + "\r\nConnection: close\r\n\r\n");

            assertTrue(answer.startsWith("HTTP/1.1 200 OK\r\n"), answer);
        }
        assertEquals(1, mock.part(name).tokenRequests().size());
    }

    /** Every tunnel ends at the same server, so only the name can be the reason for the refusal of a client. */
    @ParameterizedTest
    @ValueSource(strings = {"example.org", "other.example.org", "a.b.pia.example.org", "127.0.0.1"})
    void hasNoCertificateForAnotherHost(String other) throws Exception {
        try (Socket tunnel = tunnel(other)) {
            assertThrows(
                    SSLHandshakeException.class, () -> secure(tunnel, mock.tls().clientContext(), other));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"pia.example.org", "a.pia.example.org"})
    void hasACertificateThatOnlyTheTestTrusts(String right) throws Exception {
        try (Socket tunnel = tunnel(right)) {
            secure(tunnel, mock.tls().clientContext(), right).close();
        }
        try (Socket tunnel = tunnel(right)) {
            SSLContext ofTheJdk = SSLContext.getInstance("TLS");
            ofTheJdk.init(null, null, null);
            assertThrows(SSLHandshakeException.class, () -> secure(tunnel, ofTheJdk, right));
        }
    }

    @Test
    void asksForALogin() throws Exception {
        proxied.requireLogin("user:secret");
        String login = Base64.getEncoder().encodeToString("user:secret".getBytes(StandardCharsets.ISO_8859_1));
        String wrong = Base64.getEncoder().encodeToString("user:wrong".getBytes(StandardCharsets.ISO_8859_1));

        assertEquals(
                "HTTP/1.1 407 Proxy Authentication Required\r\nProxy-Authenticate: Basic realm=\"mock\"\r\n"
                        + "Content-Length: 5\r\n\r\nlogin",
                connect(host, ""));
        assertTrue(connect(host, "Proxy-Authorization: Basic " + wrong + "\r\n").startsWith("HTTP/1.1 407 "));
        assertEquals(
                "HTTP/1.1 200 Connection established\r\n\r\n",
                connect(host, "Proxy-Authorization: Basic " + login + "\r\n"));
    }

    @Test
    void offersTheMethodsThatTheTestNames() throws Exception {
        proxied.requireLogin("user:secret").offer("Proxy-Authenticate: Negotiate", "proxy-authenticate: NTLM");

        assertTrue(connect(host, "")
                .startsWith("HTTP/1.1 407 Proxy Authentication Required\r\nProxy-Authenticate: Negotiate\r\n"
                        + "proxy-authenticate: NTLM\r\n"));
        proxied.offer();
        assertEquals("HTTP/1.1 407 Proxy Authentication Required\r\nContent-Length: 5\r\n\r\nlogin", connect(host, ""));
    }

    @Test
    void refusesWithAnotherStatus() throws Exception {
        proxied.refuse(403);

        assertEquals("HTTP/1.1 403 Refused\r\nContent-Length: 0\r\n\r\n", connect(host, ""));
    }

    @Test
    void waitsBeforeItsAnswer() throws Exception {
        proxied.delay(Duration.ofMillis(300));

        long start = System.nanoTime();
        connect(host, "");
        assertTrue(System.nanoTime() - start >= Duration.ofMillis(300).toNanos());
    }

    @Test
    void recordsEveryRequestOfAHost() throws Exception {
        connect(host, "X-Any:  value \r\n");
        connect("another-" + host, "");

        assertEquals(
                List.of("CONNECT " + host + ":443 HTTP/1.1\r\nHost: " + host + ":443\r\nX-Any:  value \r\n\r\n"),
                proxied.requests());
        proxied.reset();
        assertEquals(List.of(), proxied.requests());
    }

    /** The answer of the proxy, up to the end of the connection or of the header lines of a tunnel. */
    private String connect(String target, String headerLines) throws IOException {
        try (Socket socket = new Socket(InetAddress.getByName("127.0.0.1"), mock.proxyPort())) {
            return connect(socket, target, headerLines);
        }
    }

    private static String connect(Socket socket, String target, String headerLines) throws IOException {
        String address = target + ":443";
        String request = "CONNECT " + address + " HTTP/1.1\r\nHost: " + address + "\r\n" + headerLines + "\r\n";
        socket.setSoTimeout(20_000);
        socket.getOutputStream().write(request.getBytes(StandardCharsets.ISO_8859_1));
        InputStream input = socket.getInputStream();
        StringBuilder answer = new StringBuilder();
        for (int next = input.read(); next >= 0; next = input.read()) {
            answer.append((char) next);
            if (answer.toString().startsWith("HTTP/1.1 200 ")
                    && answer.toString().endsWith("\r\n\r\n")) {
                break;
            }
        }
        return answer.toString();
    }

    private Socket tunnel(String target) throws IOException {
        Socket socket = new Socket(InetAddress.getByName("127.0.0.1"), mock.proxyPort());
        assertEquals("HTTP/1.1 200 Connection established\r\n\r\n", connect(socket, target, ""));
        return socket;
    }

    /** Checks the certificate and the name, as a careful client does. */
    private static SSLSocket secure(Socket tunnel, SSLContext context, String name) throws IOException {
        SSLSocket secure = (SSLSocket) context.getSocketFactory().createSocket(tunnel, name, 443, true);
        SSLParameters parameters = secure.getSSLParameters();
        parameters.setEndpointIdentificationAlgorithm("HTTPS");
        secure.setSSLParameters(parameters);
        secure.startHandshake();
        return secure;
    }

    private static String exchange(Socket socket, String request) throws IOException {
        socket.getOutputStream().write(request.getBytes(StandardCharsets.ISO_8859_1));
        return new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }
}
