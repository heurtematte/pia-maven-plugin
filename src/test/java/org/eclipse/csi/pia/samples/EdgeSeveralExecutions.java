package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** The goal runs twice in one project: with the same values, and with different ones. */
public final class EdgeSeveralExecutions extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        if (build == 1) {
            sent("my-product", "1.1.0", "target/bom.json");
            saysTimes(1, "Publishing 1 SBOM to PIA");
            return;
        }
        problems(1);
        matches("Project org.example:my-product \\(POM org.example:my-product, line \\d+\\): two executions of the goal"
                + " give different values for the same SBOM: productName\\.");
    }
}
