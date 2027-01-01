package org.eclipse.csi.pia.identity;

import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.eclipse.csi.pia.text.Text;
import org.eclipse.csi.pia.transport.ProxyRefusal;

/** Says why there is no token to send. It never contains the token, the credential or the text of an answer. */
public final class TokenFailure extends Exception {
    private static final long serialVersionUID = 1L;

    /** The step that has failed, or the rule that is broken. */
    public enum Reason {
        /** The job may not request a token, and the default variable has no value. */
        NO_WAY(
                "it is missing or empty, and the CI platform offers no request for a token to this job",
                Reason.RIGHT + " On other platforms, supply PIA_ID_TOKEN or set <tokenSource>."),
        /** The configuration asks for a request, but the job may not request a token. */
        NO_RIGHT("this job may not request a token", Reason.RIGHT),
        /** The variable is missing or empty. */
        NO_VARIABLE(
                "it is missing or empty",
                "GitLab CI: name the variable under id_tokens of this job. Jenkins: call Maven inside withCredentials."
                        + " Other platforms: set it for the step that calls Maven."),
        /** The file is missing. */
        NO_FILE("it does not exist", Reason.FILE),
        /** It is a folder, a named pipe or something else that is no file. */
        NO_REGULAR_FILE("it is no regular file", Reason.FILE),
        /** The file cannot be read. */
        UNREADABLE_FILE("it cannot be read", Reason.FILE),
        /** The file is empty. */
        EMPTY_FILE("it is empty", Reason.FILE),
        /** The platform gives an address that is not encrypted or cannot be used. */
        SERVICE_ADDRESS(
                "the address in it cannot be used",
                "The CI platform has to offer an address with HTTPS. " + Reason.CHANGED),
        /** The credential of the platform has characters that a header cannot have. */
        CREDENTIAL("its value contains characters that an HTTP header cannot have", Reason.CHANGED),
        /** The token service gave no usable answer, also after more attempts. */
        SERVICE_FAILED(
                "it has given no usable answer",
                "Start the job again. If this does not help, check the status of the platform and the proxy."),
        /** The certificate of the token service cannot be verified. */
        SERVICE_NOT_VERIFIED(
                "its certificate cannot be verified, so the credential was not sent",
                "First check whether a step of the job has changed the variable ACTIONS_ID_TOKEN_REQUEST_URL. Add a"
                        + " certificate authority to the Java installation of the job only if it belongs to your own"
                        + " organization or to the operator of the CI platform, and get its certificate from them, never"
                        + " from this connection."),
        /** A proxy asks for a login before it connects to the token service. The correction depends on the proxy. */
        PROXY_LOGIN("asks for a login before it connects, so the credential was not sent", ""),
        /** The token service names another address. */
        REDIRECT(
                "it answers with a redirect, which the plugin has not followed",
                "Check the address of the platform and the proxy."),
        /** The token service refuses the request. */
        REFUSED(
                "it refuses the request",
                "Check that the job is still running and that it has the right to request a token. This right belongs"
                        + " only in the publication job."),
        /** The token service has answered without a token. */
        NO_TOKEN_IN_ANSWER("it has sent no token", "Tell the operators of the CI platform."),
        /** Somebody has stopped Maven. */
        INTERRUPTED("the build was stopped before it has answered", "Start the job again."),
        /** The value is longer than 64 KiB. */
        TOO_LONG(
                "the value is longer than 64 KiB, so it is not a token",
                Reason.ALONE + " Create a file in the same job before Maven is called."),
        /** The value has characters that a token cannot have. */
        CHARACTERS("the value is not a token, because it contains characters that no token has", Reason.ALONE),
        /** The value does not have three parts. */
        PARTS("the value is not a token, because it does not have three parts with a dot between them", Reason.ALONE),
        /** The parts of the value do not contain what a token contains. */
        CONTENT(
                "the value is not a token, because its first two parts do not contain what a token contains",
                Reason.ALONE),
        /** The token is encrypted. */
        ENCRYPTED("the token is encrypted, and PIA cannot read it", "Ask the CI platform for a signed token."),
        /** The token has no signature. */
        NOT_SIGNED("the token is not signed", "Use the identity token of the CI platform."),
        /** The token names no audience. */
        NO_AUDIENCE("the token names no audience", Reason.AUDIENCE),
        /** The token names only other audiences. */
        OTHER_AUDIENCE("the token names another audience", Reason.AUDIENCE);

        private static final String RIGHT =
                "Give the job the right to request a token: on GitHub Actions and Gitea with"
                        + " id-token: write, on Forgejo with enable-openid-connect: true. Give it only to the publication"
                        + " job, because every job with this right can publish.";
        private static final String FILE =
                "Create the file in the same job before Maven is called, and check who may read it.";
        private static final String CHANGED = "Check whether a step of the job has changed this variable.";
        private static final String ALONE =
                "The source has to hold the token alone, without quotes, Bearer or JSON around it.";
        private static final String AUDIENCE =
                "Set the audience where the token is created, or set the option <audience> to the one that PIA expects.";

        private final String words;
        private final String correction;

        Reason(String words, String correction) {
            this.words = words;
            this.correction = correction;
        }
    }

    private final Reason reason;
    private final String source;
    private final String detail;
    private final String[] more;

    TokenFailure(Reason reason, String source, String detail) {
        this(reason, source, "", detail, List.of(), reason.correction);
    }

    /** A proxy stands between the job and the token service, and asks for a login that it does not get. */
    TokenFailure(String source, String proxy, String detail, ProxyRefusal refusal) {
        this(
                Reason.PROXY_LOGIN,
                source,
                "the proxy " + proxy + " ",
                detail,
                List.of(refusal.explanation(Text::name)),
                refusal.correction());
    }

    private TokenFailure(
            Reason reason, String source, String who, String detail, List<String> facts, String correction) {
        super(source.substring(0, 1).toUpperCase(Locale.ROOT) + source.substring(1) + ": " + who + reason.words
                + (detail.isEmpty() ? "" : " (" + detail + ")"));
        this.reason = reason;
        this.source = source;
        this.detail = detail;
        this.more = Stream.concat(facts.stream(), Stream.of("What to do next: " + correction))
                .toArray(String[]::new);
    }

    /**
     * Says what was wrong and what to do. The message of this exception is the first sentence.
     *
     * @return complete sentences, one for each line
     */
    public List<String> explanation() {
        return Stream.concat(Stream.of(getMessage() + "."), Stream.of(more)).toList();
    }

    /**
     * Names the step or the rule.
     *
     * @return what has failed
     */
    public Reason reason() {
        return reason;
    }

    /**
     * Names the way in which the plugin has tried to obtain the token.
     *
     * @return the variable, the file or the host of the token service, already cleaned
     */
    public String source() {
        return source;
    }

    /**
     * Adds what is known about the failure, such as a status or the audiences.
     *
     * @return a cleaned text, or an empty one
     */
    public String detail() {
        return detail;
    }
}
