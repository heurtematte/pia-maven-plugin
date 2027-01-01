package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 1, scenario 7: an SBOM that states another name or version than the project is probably the wrong one. */
public final class S107OtherProduct extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", build == 1 ? "other" : "my-product", build == 1 ? "1.1.0" : "1.0.0");
    }

    @Override
    protected void check(int build) {
        says("The plugin found 1 problem before it obtained a token:", "\"target/bom.json\"");
        if (build == 1) {
            says("the name \"other\"", "the artifactId \"my-product\"", "set <productName>");
        } else {
            says("the version \"1.0.0\"", "the version \"1.1.0\"", "set <productVersion>");
        }
    }
}
