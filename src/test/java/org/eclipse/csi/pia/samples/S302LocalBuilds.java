package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 3, scenario 2: a local build does not reach the phase in which an enabled project publishes. */
public final class S302LocalBuilds extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) {
        says("BUILD SUCCESS");
        nowhere("publish-sbom");
        tokenRequests(0);
    }
}
