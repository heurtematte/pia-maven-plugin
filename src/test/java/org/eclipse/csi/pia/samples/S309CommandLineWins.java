package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 3, scenario 9: every way to the command line of Maven switches off a publication that the POM asks for. */
public final class S309CommandLineWins extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        if (build == 4) {
            write(".mvn/maven.config", "-Dpia.skip=true\n");
        }
    }

    @Override
    protected void check(int build) {
        says("The publication of SBOMs is skipped: the option skip is on (command line).");
    }
}
