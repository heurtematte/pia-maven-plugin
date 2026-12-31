package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** FC-02: the first SBOM is right, but nothing is sent, because the second one is not. */
public final class Fc02SecondDiffers extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("sbom/first.json", "first", "1.1.0");
        sbom("sbom/second.json", "second", "1.0.0");
    }

    @Override
    protected void check(int build) {
        says("No SBOM was sent. The plugin found 1 problem", "\"sbom/second.json\"", "\"1.0.0\"", "\"1.1.0\"");
        saysNot("Sending SBOM");
    }
}
