package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 3, scenario 1: a project that declares or inherits the plugin publishes nothing until it is enabled. */
public final class S301NotEnabled extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("engine/target/bom.json", "engine", "1.1.0");
    }

    @Override
    protected void check(int build) {
        if (build == 1) {
            nowhere("publish-sbom");
        } else {
            saysTimes(2, "The publication of SBOMs is not enabled for this project.");
            says("<enabled>true</enabled>");
        }
    }
}
