package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** SEC-022c: a name on the command line would give several SBOMs the same name. */
public final class Sec022cNameOnTheCommandLine extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("sbom/first.json", "first", "1.1.0");
        sbom("sbom/second.json", "second", "2");
    }

    @Override
    protected void check(int build) throws IOException {
        if (build == 1) {
            says(
                    "No SBOM was sent. The plugin found 1 problem",
                    "\"sbom/second.json\"",
                    "the name \"second\"",
                    "the name \"first\" to every selected SBOM",
                    "-Dpia.productName");
        } else {
            sent("registered", "1.1.0", "target/bom.json");
            says("the SBOM states the name \"my-product\", and the configured one is \"registered\".");
        }
    }
}
