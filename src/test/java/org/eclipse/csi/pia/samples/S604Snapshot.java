package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 6, scenario 4: a dry run checks and shows a SNAPSHOT version like a release, and says that it would be left out. In the last build, its SBOM is of another version. */
public final class S604Snapshot extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", build == 2 ? "1.1.0" : "1.1.0-SNAPSHOT");
    }

    @Override
    protected void check(int build) throws IOException {
        if (build == 3) {
            problems(1);
            says("the SBOM states the version \"1.1.0-SNAPSHOT\"");
            return;
        }
        String version = build == 1 ? "1.1.0-SNAPSHOT" : "1.1.0";
        says(
                "Dry run: this would publish " + (build == 1 ? "0 SBOMs" : "1 SBOM") + " to PIA",
                build == 1 ? "Left out (skipSnapshots): \"target/bom.json\"" : "1. \"target/bom.json\"",
                "CycloneDX \"1.6\"",
                "Product \"my-product\" (artifactId of org.example:my-product)",
                "Version \"" + version + "\" (version of org.example:my-product)",
                "Asks PIA to mark it as the latest version",
                "Dry run: nothing was sent, and no token was obtained.");
    }
}
