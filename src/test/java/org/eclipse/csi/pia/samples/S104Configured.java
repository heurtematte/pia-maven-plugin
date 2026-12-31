package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 1, scenario 4: a configured name, version and latest flag take the place of the defaults. */
public final class S104Configured extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        sent("registered", "1.1", false, "target/bom.json");
        String place = build == 1 ? "(POM org.example:my-product, line " : "(command line)";
        saysInOrder(
                "Product \"registered\" " + place,
                "Version \"1.1\" " + place,
                "Asks PIA not to mark it as the latest version",
                "Sending SBOM 1 of 1");
    }
}
