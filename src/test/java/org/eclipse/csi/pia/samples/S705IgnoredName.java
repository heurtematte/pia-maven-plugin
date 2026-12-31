package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.util.List;

/** Story 7, scenario 5: a parent POM names a product and a version for its own SBOM. The project publishes under its own artifactId and version, and the log names the two places. */
public final class S705IgnoredName extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.1.0", "target/bom.json");
        for (String option : List.of("name", "version")) {
            matches("The product " + option + " from POM org.example:parent-with-a-name, line \\d+ is ignored\\.");
            saysTimes(1, "The product " + option + " from ");
        }
        saysInOrder("is ignored", "Publishing 1 SBOM to PIA");
    }
}
