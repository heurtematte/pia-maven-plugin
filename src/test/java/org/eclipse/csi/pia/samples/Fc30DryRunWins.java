package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** FC-30 and Story 3, scenario 9: the POM turns the dry run off, and the command line of a job that can get a token turns it on. */
public final class Fc30DryRunWins extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        says("Dry run: this would publish 1 SBOM to PIA", "Dry run: nothing was sent, and no token was obtained.");
        tokenRequests(0);
        begun(0);
    }
}
