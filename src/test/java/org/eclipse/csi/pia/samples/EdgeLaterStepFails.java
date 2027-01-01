package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** A step of the last module fails after the goal has run there. */
public final class EdgeLaterStepFails extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("api/target/bom.json", "api", "1.1.0");
        sbom("engine/target/bom.json", "engine", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        saysInOrder(
                ":publish-sbom (default) @ engine ---",
                ":describe (fails) @ engine ---",
                "No SBOM is published, because a project of this build has failed or was not built.");
    }
}
