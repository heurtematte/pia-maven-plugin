package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** A job that does not reach the phase {@code deploy} calls the goal next to the build. It needs no activation. */
public final class EdgeGoalNextToABuild extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.1.0", "target/bom.json");
        saysInOrder(":jar (default-jar)", ":publish-sbom (default-cli)", "Accepted by PIA");
        saysNot(":deploy (");
    }
}
