package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 1, scenario 3: without a configured name, version or latest flag, PIA receives those of the project. */
public final class S103Defaults extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.1.0", true, "target/bom.json");
        saysInOrder(
                "Product \"my-product\" (artifactId of org.example:my-product)",
                "Version \"1.1.0\" (version of org.example:my-product)",
                "Asks PIA to mark it as the latest version",
                "Sending SBOM 1 of 1");
    }
}
