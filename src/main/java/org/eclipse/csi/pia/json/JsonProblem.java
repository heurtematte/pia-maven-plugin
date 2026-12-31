package org.eclipse.csi.pia.json;

/** Says why a JSON text cannot be used. The message names a line and a column at most, never the content. */
public final class JsonProblem extends Exception {
    private static final long serialVersionUID = 1;

    JsonProblem(String message) {
        super(message);
    }
}
