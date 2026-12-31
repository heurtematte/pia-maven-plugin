package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** FC-15: the pattern finds a file in a folder that is no module. It can be published with a configured name and version. */
public final class Fc15NoModule extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("api/target/bom.json", "api", "1.1.0");
        sbom("old/target/bom.json", "old-tool", "0.9");
    }

    @Override
    protected void check(int build) throws IOException {
        if (build == 2) {
            sent("api", "1.1.0", "api/target/bom.json");
            sent("old-tool", "0.9", "old/target/bom.json");
            return;
        }
        problems(1);
        matches("\"old/target/bom.json\" \\(POM org.example:my-product, line \\d+\\): it does not lie in the build"
                + " folder of exactly one project of this build, so nothing supplies its name and its version\\.");
        says("Set <productName> and <productVersion> for it, include its module in the build, or select another file.");
    }
}
