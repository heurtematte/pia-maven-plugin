package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** FC-31: the command line skips the publication, although the POM of one module says the opposite. */
public final class Fc31SkipWins extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("api/target/bom.json", "api", "1.1.0");
        sbom("engine/target/bom.json", "engine", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        if (build == 2) {
            sent("api", "1.1.0", "api/target/bom.json");
            sent("engine", "1.1.0", "engine/target/bom.json");
            sent("my-product", "1.1.0", "target/bom.json");
            return;
        }
        saysTimes(3, "The publication of SBOMs is skipped: the option skip is on (command line).");
    }
}
