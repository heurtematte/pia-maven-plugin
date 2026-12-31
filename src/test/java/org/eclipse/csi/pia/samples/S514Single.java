package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 5, scenario 14: the pattern for all SBOMs in a project with a single module. */
public final class S514Single extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.1.0", "target/bom.json");
    }
}
