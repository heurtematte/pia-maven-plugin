package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 5, scenario 14: the pattern for all SBOMs in a project whose root has none. */
public final class S514RootWithoutSbom extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("api/target/bom.json", "api", "1.1.0");
        sbom("engine/target/bom.json", "engine", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        sent("api", "1.1.0", "api/target/bom.json");
        sent("engine", "1.1.0", "engine/target/bom.json");
    }
}
