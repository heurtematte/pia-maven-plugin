package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** With {@code --offline}, only a dry run is possible. */
public final class EdgeOffline extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) {
        if (build == 1) {
            says("The plugin found 1 problem before it obtained a token:", "it works offline", "--offline");
        } else {
            says("Dry run: this would publish 1 SBOM to PIA", "Dry run: nothing was sent", "BUILD SUCCESS");
        }
    }
}
