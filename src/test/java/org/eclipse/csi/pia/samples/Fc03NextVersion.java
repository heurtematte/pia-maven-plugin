package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** FC-03: an SBOM is published again after the branch has moved on. It does not get the next version. */
public final class Fc03NextVersion extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) {
        says("before it obtained a token", "the version \"1.1.0\"", "the version \"1.2.0\"");
    }
}
