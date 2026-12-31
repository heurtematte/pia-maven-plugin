package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.util.List;

/** Story 7, scenario 6 (FR-031): the documented parent POM. The CI job sets PUBLISH_SBOM to true and releases a project that sets nothing itself. The CycloneDX Maven plugin creates the SBOM of each module. */
public final class S706Profile extends Sample {
    @Override
    protected void check(int build) throws IOException {
        for (String module : List.of("my-api", "my-core", "my-product")) {
            String folder = module.equals("my-product") ? "" : module.substring(3) + "/";
            sent(module, "1.1.0", folder + "target/bom.json");
        }
        saysInOrder("Building my-api 1.1.0", "Publishing 3 SBOMs to PIA");
    }
}
