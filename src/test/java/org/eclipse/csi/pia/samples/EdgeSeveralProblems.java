package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** One message names all mistakes, whatever their kind, so nobody has to find them one after the other. */
public final class EdgeSeveralProblems extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("sbom/other.json", "my-product", "1.0.0");
    }

    @Override
    protected void check(int build) {
        says(
                "The plugin found 6 problems before it obtained a token:",
                "Option endpoint (",
                "Option connectTimeoutSeconds (",
                "Option latest (",
                "Element <skipp>",
                "\"sbom/missing.json\"",
                "\"sbom/other.json\"");
        saysNot("Option audience");
    }
}
