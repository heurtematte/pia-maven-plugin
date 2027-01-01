package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** SEC-022a: a module in which the goal does not run has an unknown element in the configuration of the plugin. */
public final class Sec022aElementInAnotherProject extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("api/target/bom.json", "api", "1.1.0");
        sbom("tck/target/bom.json", "tck", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        sent("api", "1.1.0", "api/target/bom.json");
        matches("^\\[WARNING\\] Element <skpi> \\(POM org.example:tck, line \\d+\\): ");
        saysTimes(1, "<skpi>");
    }
}
