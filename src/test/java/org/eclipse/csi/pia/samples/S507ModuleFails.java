package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 5, scenario 7: a module fails, and Maven continues with the others. */
public final class S507ModuleFails extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("api/target/bom.json", "api", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        saysInOrder("Building engine 1.1.0", "No SBOM is published, because a project of this build has failed");
        matches("^\\[INFO\\] api .*SUCCESS");
        matches("^\\[(INFO|ERROR)\\] engine .*FAILURE");
    }
}
