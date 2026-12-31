package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 5, scenario 15: a single module still has a SNAPSHOT version. */
public final class S515OneSnapshot extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("api/target/bom.json", "api", "1.1.0");
        sbom("engine/target/bom.json", "engine", "1.2.0-SNAPSHOT");
    }

    @Override
    protected void check(int build) throws IOException {
        sent("api", "1.1.0", "api/target/bom.json");
        sent("my-product", "1.1.0", "target/bom.json");
        says("Left out (skipSnapshots): \"engine/target/bom.json\"", ": left out (skipSnapshots)");
    }
}
