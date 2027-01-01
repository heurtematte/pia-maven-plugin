package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 5, scenario 8: a parallel build, in which one module takes much longer because it creates its SBOM. */
public final class S508Parallel extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("api/target/bom.json", "api", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        sent("api", "1.1.0", "api/target/bom.json");
        sent("engine", "1.1.0", "engine/target/bom.json");
        saysTimes(1, "Publishing 2 SBOMs to PIA");
        saysTimes(1, "Result of each selected SBOM:");
        says("Using the MultiThreadedBuilder implementation with a thread count of 4");
    }
}
