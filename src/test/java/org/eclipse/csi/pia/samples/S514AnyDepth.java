package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 5, scenario 14: the pattern for all SBOMs in a project with modules at several levels. */
public final class S514AnyDepth extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("api/target/bom.json", "api", "1.1.0");
        sbom("group/target/bom.json", "group", "1.1.0");
        sbom("group/engine/target/bom.json", "engine", "1.1.0");
        sbom("group/plugins/tck/target/bom.json", "tck", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        sent("api", "1.1.0", "api/target/bom.json");
        sent("engine", "1.1.0", "group/engine/target/bom.json");
        sent("tck", "1.1.0", "group/plugins/tck/target/bom.json");
        sent("group", "1.1.0", "group/target/bom.json");
        sent("my-product", "1.1.0", "target/bom.json");
    }
}
