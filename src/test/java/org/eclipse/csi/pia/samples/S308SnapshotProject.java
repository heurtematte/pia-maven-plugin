package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 3, scenario 8: the SBOM of a release does not get lost because the project still has a SNAPSHOT version. */
public final class S308SnapshotProject extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) {
        says("The plugin found 1 problem", "the version \"1.1.0\"", "the version \"1.1.0-SNAPSHOT\"");
        saysNot("Left out");
    }
}
