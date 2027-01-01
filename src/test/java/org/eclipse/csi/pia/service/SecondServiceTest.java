package org.eclipse.csi.pia.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import org.eclipse.csi.pia.identity.TokenFailure;
import org.eclipse.csi.pia.identity.TokenSource;
import org.eclipse.csi.pia.mock.MockPia;
import org.eclipse.csi.pia.mock.Tokens;
import org.eclipse.csi.pia.transport.Transport;
import org.junit.jupiter.api.Test;

/**
 * Sends a second service with the same client (plan.md, "Adding a PIA service"). The test for the packages makes sure
 * that neither {@code identity} nor {@code transport} can know a service.
 */
class SecondServiceTest {
    @Test
    void usesTheSameAddressTokenAndProtection() throws IOException, TokenFailure {
        List<String> received = new CopyOnWriteArrayList<>();
        byte[] answer = "{\"stored\":true}".getBytes(StandardCharsets.UTF_8);
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        server.createContext("/", exchange -> {
            received.add(exchange.getRequestMethod() + " " + exchange.getRequestURI());
            received.add(exchange.getRequestHeaders().getFirst("Authorization"));
            received.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(200, answer.length);
            exchange.getResponseBody().write(answer);
            exchange.close();
        });
        server.start();
        try {
            String endpoint = "http://127.0.0.1:" + server.getAddress().getPort() + "/pia";
            Transport transport = new Transport(Duration.ofSeconds(5), Duration.ofSeconds(5), any -> Optional.empty());
            String token = Tokens.token(MockPia.AUDIENCE);
            TokenSource source =
                    TokenSource.choose(Optional.of("env:TOKEN"), Map.of("TOKEN", token), Path.of(""), transport, true);

            PiaClient client = new PiaClient(endpoint, transport);
            Outcome outcome = client.send(source.obtain(MockPia.AUDIENCE), new ReportUpload("x"));

            assertEquals(Outcome.Result.ACCEPTED, outcome.result());
            assertEquals("", outcome.followUpAddress());
            assertEquals(List.of("POST /pia/v1/upload/report", "Bearer " + token, "{\"report\":\"x\"}"), received);
        } finally {
            server.stop(0);
        }
    }
}
