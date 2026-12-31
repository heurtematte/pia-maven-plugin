package org.eclipse.csi.pia.mock;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A port on 127.0.0.1 that only counts connections, for the tests in which the plugin must not connect at all. The HTTP
 * server of the JDK cannot do this, because it does not report a connection without a request.
 */
public final class ConnectionCounter implements AutoCloseable {
    private final AtomicInteger connections = new AtomicInteger();
    private final ServerSocket listener;

    public ConnectionCounter(int port) throws IOException {
        listener = new ServerSocket(port, 50, InetAddress.getByName("127.0.0.1"));
        Thread thread = new Thread(this::count, "connection-counter");
        thread.setDaemon(true);
        thread.start();
    }

    private void count() {
        while (!listener.isClosed()) {
            try {
                listener.accept().close();
                connections.incrementAndGet();
            } catch (IOException e) {
                // The port was closed, or the other side has gone away. A connection that failed counts too.
                if (!listener.isClosed()) {
                    connections.incrementAndGet();
                }
            }
        }
    }

    public int port() {
        return listener.getLocalPort();
    }

    /** The number of connections since the start. */
    public int connections() {
        return connections.get();
    }

    @Override
    public void close() throws IOException {
        listener.close();
    }
}
