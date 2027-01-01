package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** SEC-022b: a configured name is usual. It is suspicious only if the SBOM does not name the project either. */
public final class Sec022bOtherName extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", build == 1 ? "my-product" : "other", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        sent("registered", "1.1.0", "target/bom.json");
        String level = build == 1 ? "INFO\\]     " : "WARNING\\]";
        String stated = build == 1 ? "my-product" : "other";
        matches("^\\[" + level + " \"target/bom\\.json\": .* \"" + stated + "\", .* \"registered\"\\.");
        saysInOrder("\"" + stated + "\", and the configured one is \"registered\"", "Sending SBOM 1 of 1");
    }
}
