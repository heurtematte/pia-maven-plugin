package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 1, scenario 9: an SBOM that does not say what it describes cannot be compared with the project. */
public final class S109StatesNothing extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", build == 1 ? null : "my-product", build == 1 ? "1.1.0" : null);
    }

    @Override
    protected void check(int build) {
        says("The plugin found 1 problem before it obtained a token:", "\"target/bom.json\"");
        if (build == 1) {
            says("the SBOM states no name", "\"my-product\"", "set <productName>");
        } else {
            says("the SBOM states no version", "\"1.1.0\"", "set <productVersion>");
        }
    }
}
