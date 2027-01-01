package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** A build that enables only the root project, although a module asks for the dry run and another one selects an SBOM too. After a direct call, and if nobody is enabled, all projects take part. */
public final class EdgePartlyEnabledDryRun extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("api/target/bom.json", "api", "1.1.0");
        sbom("engine/target/bom.json", "engine", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        says(
                "Dry run: this would publish " + (build == 1 ? 2 : 3) + " SBOMs to PIA",
                "1. \"target/bom.json\"",
                "2. \"api/target/bom.json\"",
                "Dry run: nothing was sent, and no token was obtained.");
        if (build == 1) {
            nowhere("\"engine/target/bom.json\"");
        } else {
            says("3. \"engine/target/bom.json\"");
        }
        tokenRequests(0);
    }
}
