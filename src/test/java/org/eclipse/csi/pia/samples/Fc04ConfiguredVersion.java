package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** FC-04: a configured version counts, but nobody can overlook that the SBOM states another one. */
public final class Fc04ConfiguredVersion extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.1.1", "target/bom.json");
        matches("^\\[WARNING\\] \"target/bom\\.json\": the SBOM states the version \"1\\.1\\.0\", .*\"1\\.1\\.1\"");
        saysInOrder("[WARNING] \"target/bom.json\"", "Sending SBOM 1 of 1");
    }
}
