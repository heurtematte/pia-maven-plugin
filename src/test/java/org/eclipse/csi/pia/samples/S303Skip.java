package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 3, scenario 3: nobody notices any other mistake in a skipped project (FR-004). */
public final class S303Skip extends Sample {
    private static final String SKIPPED = "The publication of SBOMs is skipped: the option skip is on (";

    @Override
    protected void prepare(int build) throws IOException {
        write("target/bom.json", "This is no SBOM.");
        write("engine/target/bom.json", "This is no SBOM.");
    }

    @Override
    protected void check(int build) {
        switch (build) {
            case 1 -> saysTimes(2, SKIPPED + "command line).");
            case 2 -> saysTimes(2, SKIPPED + "POM org.example:my-product, line ");
            default -> saysTimes(1, SKIPPED + "POM org.example:engine, line ");
        }
        saysNot("not an address", "maybe", "No SBOM was sent");
    }
}
