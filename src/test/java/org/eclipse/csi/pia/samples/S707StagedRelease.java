package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;

/** Story 7, scenario 7: build 1 stages the release and publishes nothing. Build 2 is the later job, which has only the POM and the SBOM that was staged. */
public final class S707StagedRelease extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        if (build == 2) {
            write(
                    "later/target/bom.json",
                    Files.readString(
                            folder().resolve("target/deployed").resolve(SetupParent.staged("my-product", "1.1.0"))));
        }
    }

    @Override
    protected void check(int build) throws IOException {
        if (build == 1) {
            says("BUILD SUCCESS");
            nowhere(":publish-sbom");
        } else {
            sent("my-product", "1.1.0", "target/bom.json");
        }
    }
}
