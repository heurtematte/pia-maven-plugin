package org.eclipse.csi.pia.mock;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Plays an HTTP proxy on 127.0.0.1. It never contacts the host that a client names: every tunnel ends at the HTTPS port
 * of the mock. The first label of the host names the test, because the first request of a client contains nothing else.
 */
public final class MockProxy implements AutoCloseable {
    /** What the proxy does for one host, and what it has received for it. */
    public static final class Host {
        private static final List<String> BASIC = List.of("Proxy-Authenticate: Basic realm=\"mock\"");

        private final List<String> requests = new CopyOnWriteArrayList<>();
        private volatile List<String> offers = BASIC;
        private volatile String login;
        private volatile int refusal;
        private volatile Duration delay = Duration.ZERO;

        private Host() {}

        /** Answers every request without this login, such as {@code user:password}, with 407. */
        public Host requireLogin(String userAndPassword) {
            login = "Proxy-Authorization: Basic "
                    + Base64.getEncoder().encodeToString(userAndPassword.getBytes(StandardCharsets.ISO_8859_1));
            return this;
        }

        /** The header lines of a 407 that name the methods for a login. Without this call, it is only Basic. */
        public Host offer(String... headerLines) {
            offers = List.of(headerLines);
            return this;
        }

        /** Answers with this status, such as 403, even if the login is right. */
        public Host refuse(int status) {
            refusal = status;
            return this;
        }

        /** Waits before every answer. */
        public Host delay(Duration time) {
            delay = time;
            return this;
        }

        /** The exact text of every request, up to the empty line at its end. */
        public List<String> requests() {
            return List.copyOf(requests);
        }

        /** Forgets everything, before the next build of the same sample. */
        public void reset() {
            requests.clear();
            offers = BASIC;
            login = null;
            refusal = 0;
            delay = Duration.ZERO;
        }
    }

    private interface Task {
        void run() throws IOException, InterruptedException;
    }

    private final Map<String, Host> hosts = new ConcurrentHashMap<>();
    private final ServerSocket listener;
    private final int target;

    MockProxy(int port, int target) throws IOException {
        this.target = target;
        this.listener = new ServerSocket(port, 50, InetAddress.getByName("127.0.0.1"));
        start(() -> {
            while (true) {
                Socket client = listener.accept();
                start(() -> serve(client));
            }
        });
    }

    int port() {
        return listener.getLocalPort();
    }

    /** The part of the proxy for all hosts whose name begins with this label. */
    public Host host(String label) {
        return hosts.computeIfAbsent(label, name -> new Host());
    }

    @Override
    public void close() throws IOException {
        listener.close();
    }

    private void serve(Socket client) throws IOException, InterruptedException {
        try (client) {
            InputStream input = client.getInputStream();
            StringBuilder head = new StringBuilder();
            while (head.indexOf("\r\n\r\n") < 0) {
                int next = input.read();
                if (next < 0) {
                    return;
                }
                head.append((char) next);
            }
            String request = head.toString();
            Host host = host(request.replaceFirst("(?s)^\\S+ ([^.: ]*).*", "$1"));
            host.requests.add(request);
            Thread.sleep(host.delay.toMillis());
            if (host.login != null && request.lines().noneMatch(host.login::equals)) {
                String offers = String.join(
                        "", host.offers.stream().map(line -> line + "\r\n").toList());
                answer(client, "407 Proxy Authentication Required\r\n" + offers + "Content-Length: 5\r\n\r\nlogin");
            } else if (host.refusal != 0) {
                answer(client, host.refusal + " Refused\r\nContent-Length: 0\r\n\r\n");
            } else {
                tunnel(client);
            }
        }
    }

    private void tunnel(Socket client) throws IOException {
        try (Socket server = new Socket(InetAddress.getByName("127.0.0.1"), target)) {
            answer(client, "200 Connection established\r\n\r\n");
            start(() -> {
                // The end of the connection of the server is also the end of that of the client.
                try (client) {
                    server.getInputStream().transferTo(client.getOutputStream());
                }
            });
            client.getInputStream().transferTo(server.getOutputStream());
        }
    }

    private static void answer(Socket client, String text) throws IOException {
        client.getOutputStream().write(("HTTP/1.1 " + text).getBytes(StandardCharsets.ISO_8859_1));
        client.getOutputStream().flush();
    }

    private static void start(Task task) {
        Thread thread = new Thread(
                () -> {
                    try {
                        task.run();
                    } catch (IOException e) {
                        // The other side has closed the connection, or the test has closed the proxy.
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                },
                "mock-proxy");
        thread.setDaemon(true);
        thread.start();
    }
}
