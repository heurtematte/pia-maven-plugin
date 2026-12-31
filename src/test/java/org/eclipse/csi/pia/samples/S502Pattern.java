package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 5, scenario 2: a pattern finds the SBOM of each module. */
public final class S502Pattern extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("api/target/bom.json", "api", "1.1.0");
        sbom("engine/target/bom.json", "engine", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        sent("api", "1.1.0", "api/target/bom.json");
        sent("engine", "1.1.0", "engine/target/bom.json");
        matches("1\\. \"api/target/bom.json\"$");
        saysInOrder(
                "Publishing 2 SBOMs to PIA",
                "\"api/target/bom.json\"",
                "Product \"api\" (artifactId of org.example:api)",
                "Version \"1.1.0\" (version of org.example:api)",
                "\"engine/target/bom.json\"",
                "Product \"engine\" (artifactId of org.example:engine)",
                "Sending SBOM 1 of 2",
                "Sending SBOM 2 of 2");
    }
}
