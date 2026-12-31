package org.eclipse.csi.pia.transport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Flow;
import org.eclipse.csi.pia.mock.MockAnswer;
import org.eclipse.csi.pia.mock.MockPia;
import org.eclipse.csi.pia.transport.Answer.Failure;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** SEC-016c and research.md, R13: a request is sent at most once, and the plugin knows whether that was possible. */
class OnceBodyTest {
    private static final Duration LIMIT = Duration.ofSeconds(10);

    private final Transport transport = new Transport(LIMIT, LIMIT, address -> Optional.empty());

    private Answer post(URI address, String body) {
        return transport
                .post(address, Map.of(), () -> BodyPublishers.ofString(body), answer -> false)
                .last();
    }

    /** The Java property {@code jdk.httpclient.enableAllMethodRetry}, which {@code pom.xml} sets, has no effect. */
    @Test
    void sendsTheBodyOnceAlthoughTheClientOfTheJdkRepeatsIt() throws Exception {
        MockPia mock = MockPia.shared();
        MockPia.Part part = mock.part("once");
        URI address = URI.create(mock.address("once") + "/v1/upload/sbom");
        part.answerEveryUpload(MockAnswer.cutAfterTheRequest());
        HttpRequest request = HttpRequest.newBuilder(address)
                .POST(BodyPublishers.ofString("{}"))
                .build();
        assertThrows(IOException.class, () -> HttpClient.newHttpClient().send(request, BodyHandlers.discarding()));
        assertEquals(2, part.uploads().size(), "an ordinary client has to send the body twice");

        Answer answer = post(address, "{}");

        assertEquals(3, part.begunUploads());
        assertEquals(3, part.uploads().size());
        assertEquals(Failure.LOST, answer.failure());
        assertTrue(answer.bodyRequested());
    }

    /** Before the body, inside of it, and just before its end. */
    @ParameterizedTest
    @ValueSource(ints = {0, 1, 500_000, 999_999})
    void doesNotKnowTheResultIfTheConnectionIsCutInsideTheRequest(int bytes) throws IOException {
        MockPia mock = MockPia.shared();
        String name = "cut-after-" + bytes;
        mock.part(name).answerEveryUpload(MockAnswer.cutAfter(bytes));

        Answer answer = post(URI.create(mock.address(name) + "/v1/upload/sbom"), "x".repeat(1_000_000));

        assertEquals(Failure.LOST, answer.failure());
        assertTrue(answer.bodyRequested());
        assertEquals(1, mock.part(name).begunUploads());
    }

    @Test
    void handsOutTheBodyOnce() {
        OnceBody body = new OnceBody(BodyPublishers.ofString("abc"));
        assertFalse(body.started().isDone());

        assertEquals(3, body.contentLength());
        Receiver first = new Receiver();
        body.subscribe(first);

        assertTrue(body.started().isDone());
        assertEquals("abc", first.text.toString());
        assertThrows(IllegalStateException.class, body::contentLength);
        Receiver second = new Receiver();
        body.subscribe(second);
        assertEquals("", second.text.toString());
        assertInstanceOf(IOException.class, second.problem);
    }

    @Test
    void canBeLockedOnlyBeforeTheClientHasAsked() {
        OnceBody untouched = new OnceBody(BodyPublishers.ofString("abc"));
        assertTrue(untouched.lock());
        assertThrows(IllegalStateException.class, untouched::contentLength);
        Receiver receiver = new Receiver();
        untouched.subscribe(receiver);
        assertEquals("", receiver.text.toString());
        assertInstanceOf(IOException.class, receiver.problem);
        assertFalse(untouched.started().isDone());

        OnceBody asked = new OnceBody(BodyPublishers.ofString("abc"));
        asked.contentLength();
        assertFalse(asked.lock());
        asked.subscribe(new Receiver());
        assertFalse(asked.lock());
    }

    private static final class Receiver implements Flow.Subscriber<ByteBuffer> {
        private final StringBuilder text = new StringBuilder();
        private Throwable problem;

        @Override
        public void onSubscribe(Flow.Subscription subscription) {
            subscription.request(Long.MAX_VALUE);
        }

        @Override
        public void onNext(ByteBuffer part) {
            text.append(StandardCharsets.UTF_8.decode(part));
        }

        @Override
        public void onError(Throwable reason) {
            problem = reason;
        }

        @Override
        public void onComplete() {}
    }
}
