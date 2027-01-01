package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** FC-12: a job that can get a token asks for a dry run with a value that is not valid. */
public final class Fc12DryRunYes extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) {
        says(
                "The plugin found 1 problem before it obtained a token:",
                "Option dryRun (command line): the value \"" + (build == 1 ? "yes" : "1") + "\" is not valid.",
                "Use true or false.");
        tokenRequests(0);
    }
}
