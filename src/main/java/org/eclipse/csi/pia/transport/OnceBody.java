package org.eclipse.csi.pia.transport;

import java.io.IOException;
import java.net.http.HttpRequest.BodyPublisher;
import java.nio.ByteBuffer;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Flow;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The body of one request, which the HTTP client gets only once. The client asks for the length of the body when the
 * connection is complete, and before it writes the first byte of the request. If it has never asked, nothing was sent.
 */
final class OnceBody implements BodyPublisher {
    private enum State {
        UNTOUCHED,
        LENGTH_GIVEN,
        CONTENT_GIVEN,
        LOCKED
    }

    private final BodyPublisher content;
    private final AtomicReference<State> state = new AtomicReference<>(State.UNTOUCHED);
    private final CompletableFuture<Void> started = new CompletableFuture<>();

    OnceBody(BodyPublisher content) {
        this.content = content;
    }

    @Override
    public long contentLength() {
        if (!state.compareAndSet(State.UNTOUCHED, State.LENGTH_GIVEN)) {
            throw new IllegalStateException("The body was already handed out or is locked");
        }
        started.complete(null);
        return content.contentLength();
    }

    @Override
    public void subscribe(Flow.Subscriber<? super ByteBuffer> subscriber) {
        if (state.compareAndSet(State.LENGTH_GIVEN, State.CONTENT_GIVEN)) {
            content.subscribe(subscriber);
            return;
        }
        subscriber.onSubscribe(NoSubscription.INSTANCE);
        subscriber.onError(new IOException("The body was already handed out or is locked"));
    }

    /** Ends when the client asks for the length, so when the connection is complete. */
    CompletableFuture<Void> started() {
        return started;
    }

    /**
     * Makes sure that the client cannot get the body any more.
     *
     * @return whether nothing was sent. Otherwise, the client has already asked, and nobody knows what it has sent
     */
    boolean lock() {
        return state.compareAndSet(State.UNTOUCHED, State.LOCKED);
    }
}
