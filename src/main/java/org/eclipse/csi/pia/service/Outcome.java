package org.eclipse.csi.pia.service;

import java.util.Optional;

/**
 * What the plugin knows after a call to PIA (FR-025). Every text can be shown as it is. An empty one stands for none.
 *
 * @param category what has happened
 * @param result whether PIA has the content
 * @param status the status of the answer, or 0 if there is no complete one
 * @param requestId the request ID of the answer
 * @param requestIdOfPia whether the request ID has the form that PIA uses. Otherwise, another server may have answered
 * @param followUpAddress where a person can follow the processing. The plugin never calls it
 * @param explanation the explanation of the server
 * @param location where a redirect leads. The plugin never follows it
 * @param versionPossible whether the service behind PIA may have refused the content, but created the version (FR-028)
 * @param failure what has happened instead of a complete answer
 * @param notVerified whether the certificate does not prove that this is the right server
 * @param attempts how often the plugin has tried
 * @param proxy host and port of the proxy, if one was used and there was no connection to PIA
 * @param proxyRefusal why the plugin has not logged in at the proxy, if the proxy asks for a login
 */
public record Outcome(
        Category category,
        Result result,
        int status,
        String requestId,
        boolean requestIdOfPia,
        String followUpAddress,
        String explanation,
        String location,
        boolean versionPossible,
        String failure,
        boolean notVerified,
        int attempts,
        String proxy,
        Optional<ProxyLoginMissing> proxyRefusal) {
    /**
     * What a message says about a proxy that asks for a login.
     *
     * @param explanation what the proxy offers, and why the plugin has stopped
     * @param correction what helps
     */
    public record ProxyLoginMissing(String explanation, String correction) {}

    /** The categories of FR-025. */
    public enum Category {
        SUCCESS("success"),
        AUTHENTICATION_OR_AUTHORIZATION("authentication or authorization"),
        INVALID_REQUEST("invalid request"),
        REFUSAL("refusal by PIA, the service behind it or a server in between"),
        REDIRECT("redirect"),
        SERVER_ERROR("server error"),
        UNEXPECTED_ANSWER("unexpected answer"),
        TRANSPORT_ERROR("transport error");

        private final String words;

        Category(String words) {
            this.words = words;
        }

        /** Returns the words for a message. */
        @Override
        public String toString() {
            return words;
        }
    }

    /** What has become of the content. */
    public enum Result {
        ACCEPTED("accepted"),
        NOT_PUBLISHED("not published"),
        UNKNOWN("unknown");

        private final String words;

        Result(String words) {
            this.words = words;
        }

        /** Returns the words for a message. */
        @Override
        public String toString() {
            return words;
        }
    }

    /**
     * Tells whether the token may have left this machine.
     *
     * @return {@code false} only if it is certain that no server has received it
     */
    public boolean serverMayHaveToken() {
        return category != Category.TRANSPORT_ERROR || result == Result.UNKNOWN;
    }
}
