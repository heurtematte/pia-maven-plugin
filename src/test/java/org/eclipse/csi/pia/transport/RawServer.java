package org.eclipse.csi.pia.transport;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** A server that a test controls byte by byte. It knows neither HTTP nor TLS. */
final class RawServer implements AutoCloseable {
    /** What the server does with a connection, which it closes afterwards. */
    interface Conversation {
        void hold(RawServer server, Socket client) throws IOException;
    }

    private final ServerSocket listener = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
    private final List<String> requests = new CopyOnWriteArrayList<>();

    RawServer(Conversation conversation) throws IOException {
        Thread thread = new Thread(() -> serve(conversation), "raw-server");
        thread.setDaemon(true);
        thread.start();
    }

    /** Answers every request with this text and keeps the connection open for another request. */
    static RawServer answering(String answer) throws IOException {
        return new RawServer((server, client) -> {
            while (server.readHead(client)) {
                client.getOutputStream().write(answer.getBytes(StandardCharsets.ISO_8859_1));
                client.getOutputStream().flush();
            }
        });
    }

    private void serve(Conversation conversation) {
        while (!listener.isClosed()) {
            try {
                Socket client = listener.accept();
                Thread thread = new Thread(
                        () -> {
                            try (client) {
                                conversation.hold(this, client);
                            } catch (IOException e) {
                                // The client has closed the connection.
                            }
                        },
                        "raw-server");
                thread.setDaemon(true);
                thread.start();
            } catch (IOException e) {
                // The test has ended.
            }
        }
    }

    /** Reads up to the empty line behind the headers. Returns {@code false} at the end of the connection. */
    boolean readHead(Socket client) throws IOException {
        StringBuilder head = new StringBuilder();
        while (head.indexOf("\r\n\r\n") < 0) {
            int next = client.getInputStream().read();
            if (next < 0) {
                return false;
            }
            head.append((char) next);
        }
        requests.add(head.toString());
        return true;
    }

    /** The headers of every request, as they have arrived. */
    List<String> requests() {
        return List.copyOf(requests);
    }

    URI address(String scheme) {
        return URI.create(scheme + "://127.0.0.1:" + listener.getLocalPort() + "/path?a=b");
    }

    @Override
    public void close() throws IOException {
        listener.close();
    }
}
