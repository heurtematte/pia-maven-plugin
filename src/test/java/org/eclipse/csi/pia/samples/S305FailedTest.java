package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 3, scenario 5: after a failed test, nothing is published, whatever Maven does with the other projects. */
public final class S305FailedTest extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("single/target/bom.json", "single", "1.1.0");
        sbom("engine/target/bom.json", "engine", "1.1.0");
    }

    @Override
    protected void check(int build) {
        says("This test always fails.");
        if (build == 1) {
            saysNot(":publish-sbom (");
            return;
        }
        says("At the end of the build, the SBOMs of this project are published if every project has succeeded.");
        saysTimes(1, "This project selects no SBOM itself.");
        saysTimes(1, "No SBOM is published, because a project of this build has failed or was not built.");
        says(build == 2 ? "BUILD FAILURE" : "Build failures were ignored.");
    }
}
