package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 7, scenario 8: a job of its own has only the POMs of the project and the SBOMs of the release. It needs no activation, and no other goal runs. */
public final class S708SeparateJob extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("core/target/bom.json", "my-core", "1.1.0");
        sbom("api/target/bom.json", "my-api", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-api", "1.1.0", "api/target/bom.json");
        sent("my-core", "1.1.0", "core/target/bom.json");
        sent("my-product", "1.1.0", "target/bom.json");
        saysTimes(3, "[INFO] --- ");
        saysTimes(3, ":publish-sbom (default-cli) @ ");
    }
}
