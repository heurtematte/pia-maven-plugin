package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Two projects share a build folder, so the file in it belongs to neither of them. */
public final class EdgeSharedBuildFolder extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("out/bom.json", "api", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        if (build == 2) {
            sent("api", "1.1.0", "out/bom.json");
            return;
        }
        problems(1);
        matches("\"out/bom.json\" \\(POM org.example:my-product, line \\d+\\): it does not lie in the build"
                + " folder of exactly one project of this build, so nothing supplies its name and its version\\.");
        says("Set <productName> and <productVersion> for it, include its module in the build, or select another file.");
    }
}
