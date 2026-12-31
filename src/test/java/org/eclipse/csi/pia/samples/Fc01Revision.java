package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** FC-01: the build job got the version with {@code -Drevision}, and the publication job did not. */
public final class Fc01Revision extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "2.1.0");
    }

    @Override
    protected void check(int build) {
        says("before it obtained a token", "the version \"2.1.0\"", "the version \"0-SNAPSHOT\"");
        tokenRequests(0);
    }
}
