package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** A server in front of PIA refuses a very large SBOM as soon as it has seen the headers. */
public final class EdgeEarly413 extends Sample {
    private static final int LENGTH = 20_000_000;

    @Override
    protected void prepare(int build) throws IOException {
        write(
                "target/bom.json",
                sbomText("my-product", "1.1.0", "1.6")
                        .replace("\"version\": 1,", "\"version\": 1, \"$comment\": \"" + "x".repeat(LENGTH) + "\","));
        ServerSocket listener = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
        property("address", "http://127.0.0.1:" + listener.getLocalPort());
        Thread server = new Thread(() -> answer(listener));
        server.setDaemon(true);
        server.start();
    }

    /** The mock of PIA always reads the complete request, so this sample needs a server of its own. */
    private static void answer(ServerSocket listener) {
        try (listener;
                Socket client = listener.accept()) {
            StringBuilder head = new StringBuilder();
            while (head.indexOf("\r\n\r\n") < 0) {
                head.append((char) client.getInputStream().read());
            }
            client.getOutputStream()
                    .write("HTTP/1.1 413 Content Too Large\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                            .getBytes(StandardCharsets.US_ASCII));
            client.shutdownOutput();
            // Closing at once would take the answer away from a client that is still sending.
            client.getInputStream().skip(Long.MAX_VALUE);
        } catch (IOException e) {
            // The client has closed the connection.
        }
    }

    @Override
    protected void check(int build) throws IOException {
        long size = Files.size(folder().resolve("target/bom.json"));
        saysInOrder(
                "SBOM: \"target/bom.json\" (" + size + " bytes), \"my-product\" \"1.1.0\". Result: not published.",
                "The server answered with the status 413.",
                "The answer has no request ID, so it may come from another server, such as a proxy.",
                "What to do next: Read the explanation.",
                "a server in between may not accept the size.");
    }
}
