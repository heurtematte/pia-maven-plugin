package org.eclipse.csi.pia.transport;

import java.io.ByteArrayOutputStream;
import java.net.http.HttpResponse.BodySubscriber;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;

/** Reads the beginning of an answer and closes the connection if there is more. */
final class LimitedBody implements BodySubscriber<LimitedBody.Content> {
    private static final int LIMIT = 64 * 1024;

    /** What was read, and whether the answer had more. */
    record Content(byte[] bytes, boolean cut) {}

    private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    private final CompletableFuture<Content> content = new CompletableFuture<>();
    private Flow.Subscription subscription = NoSubscription.INSTANCE;

    @Override
    public CompletionStage<Content> getBody() {
        return content;
    }

    @Override
    public void onSubscribe(Flow.Subscription answer) {
        subscription = answer;
        subscription.request(1);
    }

    @Override
    public void onNext(List<ByteBuffer> parts) {
        for (ByteBuffer part : parts) {
            byte[] next = new byte[Math.min(part.remaining(), LIMIT - bytes.size())];
            part.get(next);
            bytes.writeBytes(next);
            if (part.hasRemaining()) {
                subscription.cancel();
                content.complete(new Content(bytes.toByteArray(), true));
                return;
            }
        }
        subscription.request(1);
    }

    @Override
    public void onError(Throwable reason) {
        content.completeExceptionally(reason);
    }

    @Override
    public void onComplete() {
        content.complete(new Content(bytes.toByteArray(), false));
    }
}
