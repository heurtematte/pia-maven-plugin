package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 3, scenario 7: a job that builds every commit publishes only the release. */
public final class S307Snapshot extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", build == 1 ? "1.1.0-SNAPSHOT" : "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        says("BUILD SUCCESS");
        if (build == 1) {
            saysTimes(1, "Left out (skipSnapshots): \"target/bom.json\"");
            says("Version \"1.1.0-SNAPSHOT\"", "Nothing was sent, because every selected SBOM is left out.");
        } else {
            sent("my-product", "1.1.0", "target/bom.json");
            saysNot("Left out");
        }
    }
}
