package org.eclipse.csi.pia.transport;

import java.util.Optional;

/**
 * What came back from one attempt to call a server.
 *
 * @param bodyRequested whether the HTTP client has asked for the body of the request. If not, nothing was sent. A status
 *     then comes from a proxy
 * @param status the status of a complete answer, otherwise 0
 * @param requestId the header {@code X-Request-ID} of the answer, or an empty text
 * @param location the header {@code Location} of the answer, or an empty text
 * @param body the body of the answer, at most 64 KiB
 * @param cut whether the body was longer
 * @param proxyRefusal why a proxy that asks for a login has not got it. Otherwise nothing
 * @param failure why there is no complete answer
 */
public record Answer(
        boolean bodyRequested,
        int status,
        String requestId,
        String location,
        byte[] body,
        boolean cut,
        Optional<ProxyRefusal> proxyRefusal,
        Failure failure) {
    /** Why there is no complete answer. */
    public enum Failure {
        /** There is a complete answer. */
        NONE,
        /** There was no connection to the server, or a proxy has refused it. */
        NO_CONNECTION,
        /** The time limit for the connection has passed. */
        CONNECT_LIMIT,
        /** The certificate does not prove that this is the right server. */
        NOT_VERIFIED,
        /** The connection was lost, or the answer is no correct HTTP. */
        LOST,
        /** The time limit for the answer has passed. */
        ANSWER_LIMIT,
        /** Somebody has stopped Maven. */
        INTERRUPTED
    }

    /** Shows no text of the server, because a server can repeat the token anywhere. */
    @Override
    public String toString() {
        return "answer with the status " + status + " (its content is not shown)";
    }

    static Answer none(boolean bodyRequested, Failure failure) {
        return new Answer(bodyRequested, 0, "", "", new byte[0], false, Optional.empty(), failure);
    }
}
