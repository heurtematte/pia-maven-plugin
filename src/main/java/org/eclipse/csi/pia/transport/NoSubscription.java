package org.eclipse.csi.pia.transport;

import java.util.concurrent.Flow;

/** Stands for a stream without content. */
enum NoSubscription implements Flow.Subscription {
    INSTANCE;

    @Override
    public void request(long number) {
        // There is nothing to send.
    }

    @Override
    public void cancel() {
        // There is nothing to stop.
    }
}
