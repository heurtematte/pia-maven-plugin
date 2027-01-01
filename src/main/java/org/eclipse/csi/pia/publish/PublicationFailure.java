package org.eclipse.csi.pia.publish;

import java.util.List;

/**
 * The one message with which the build fails. It takes only words of the plugin and no other exception, because Maven
 * also prints the message of a cause, which can contain a secret.
 */
public final class PublicationFailure extends Exception {
    private static final long serialVersionUID = 1L;

    PublicationFailure(List<String> lines) {
        super(String.join("\n", lines), null, false, false);
    }
}
