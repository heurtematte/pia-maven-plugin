package org.eclipse.csi.pia.sbom;

/** Says why a file is refused. The message continues a sentence about the file and never quotes its content. */
public final class SbomProblem extends Exception {
    private static final long serialVersionUID = 1L;

    SbomProblem(String message) {
        super(message);
    }
}
