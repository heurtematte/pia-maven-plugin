package org.eclipse.csi.pia.mock;

import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.UnaryOperator;

/** An answer that a test puts in the place of the one that the mock would give. */
public final class MockAnswer {
    private static final byte[] SPACES = " ".repeat(8192).getBytes(StandardCharsets.US_ASCII);

    /** Writes the status line, the headers and the body. */
    private interface Writer {
        void write(HttpExchange exchange, String token) throws IOException, InterruptedException;
    }

    private final Map<String, String> headers;
    private final Duration delay;
    private final long bytesToRead;
    private final Writer writer;

    private MockAnswer(Map<String, String> headers, Duration delay, long bytesToRead, Writer writer) {
        this.headers = headers;
        this.delay = delay;
        this.bytesToRead = bytesToRead;
        this.writer = writer;
    }

    private static MockAnswer answer(Writer writer) {
        return new MockAnswer(Map.of("Content-Type", "application/json"), Duration.ZERO, Long.MAX_VALUE, writer);
    }

    public static MockAnswer of(int status, String body) {
        return quoting(status, token -> body);
    }

    /** An answer that repeats the token of the request, or a part of it, as a careless server does. */
    public static MockAnswer quoting(int status, UnaryOperator<String> body) {
        return answer((exchange, token) -> {
            byte[] bytes = body.apply(token).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                exchange.getResponseBody().write(bytes);
            }
        });
    }

    public static MockAnswer redirect(int status, String location) {
        return of(status, "").header("Location", location);
    }

    /** Sends one byte of the body after the other, with a pause before each of them. */
    public static MockAnswer slowly(int status, String body, Duration pause) {
        return answer((exchange, token) -> {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            for (byte next : bytes) {
                Thread.sleep(pause.toMillis());
                exchange.getResponseBody().write(next);
                exchange.getResponseBody().flush();
            }
        });
    }

    /** A body that never ends. The mock stops as soon as the client closes the connection. */
    public static MockAnswer endless(int status) {
        return answer((exchange, token) -> {
            exchange.sendResponseHeaders(status, 0);
            OutputStream body = exchange.getResponseBody();
            while (true) {
                body.write(SPACES);
            }
        });
    }

    /** Announces the complete body, sends only its first half, and closes the connection. */
    public static MockAnswer cutInside(int status, String body) {
        return answer((exchange, token) -> {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes, 0, bytes.length / 2);
            exchange.getResponseBody().flush();
        });
    }

    /** Reads this number of bytes of the request body and closes the connection without an answer. */
    public static MockAnswer cutAfter(long bytesOfTheRequest) {
        return new MockAnswer(Map.of(), Duration.ZERO, bytesOfTheRequest, (exchange, token) -> {});
    }

    /** Reads the complete request and closes the connection without an answer. */
    public static MockAnswer cutAfterTheRequest() {
        return cutAfter(Long.MAX_VALUE);
    }

    /** Sets a header of the answer. The value {@code null} removes one that the mock would send. */
    public MockAnswer header(String name, String value) {
        Map<String, String> more = new LinkedHashMap<>(headers);
        more.put(name, value);
        return new MockAnswer(more, delay, bytesToRead, writer);
    }

    /** Waits before the first byte of the answer. */
    public MockAnswer after(Duration time) {
        return new MockAnswer(headers, time, bytesToRead, writer);
    }

    /** How much of the request body the mock reads before it answers. */
    long bytesToRead() {
        return bytesToRead;
    }

    void send(HttpExchange exchange, String token) throws IOException, InterruptedException {
        Thread.sleep(delay.toMillis());
        headers.forEach((name, value) -> {
            if (value == null) {
                exchange.getResponseHeaders().remove(name);
            } else {
                exchange.getResponseHeaders().set(name, value);
            }
        });
        writer.write(exchange, token);
    }
}
