package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;

/** Story 6, scenario 1: a dry run needs no activation, no token and no network. The token file and the proxy do not exist. */
public final class S601DryRun extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        String file = Files.readString(folder().resolve("target/bom.json"));
        says(
                "BUILD SUCCESS",
                "Dry run: this would publish 1 SBOM to PIA",
                "Address:  https://pia.example.org (POM org.example:my-product, line ",
                "Audience: \"pia.example.org\" (POM org.example:my-product, line ",
                "1. \"target/bom.json\"",
                ", " + file.length() + " bytes, CycloneDX \"1.6\"",
                "Product \"my-product\" (artifactId of org.example:my-product)",
                "Version \"1.1.0\" (version of org.example:my-product)",
                "Asks PIA to mark it as the latest version",
                "Dry run: nothing was sent, and no token was obtained.");
        matches("SHA-256 [0-9a-f]{64}, ");
        saysNot("Publishing", "Sending");
        if (build == 1) {
            says("The publication of SBOMs is not enabled for this project.");
        }
    }
}
