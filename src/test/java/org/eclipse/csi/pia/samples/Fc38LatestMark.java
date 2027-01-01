package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** FC-38: turning the flag off in a second publication is only a request, and the plugin does not say more. */
public final class Fc38LatestMark extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.0.1");
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.0.1", build == 1, "target/bom.json");
        says("Asks PIA " + (build == 1 ? "" : "not ") + "to mark it as the latest version");
        saysTimes(1, "latest version");
    }
}
