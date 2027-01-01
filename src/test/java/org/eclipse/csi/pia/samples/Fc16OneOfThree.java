package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** FC-16: only one of three SBOMs belongs to a module that is not in the build. */
public final class Fc16OneOfThree extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("api/target/bom.json", "api", "1.1.0");
        sbom("engine/target/bom.json", "engine", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        problems(1);
        matches("\"engine/target/bom.json\" \\(POM org.example:my-product, line \\d+\\): it does not lie in the build"
                + " folder of exactly one project of this build, so nothing supplies its name and its version\\.");
        says("Set <productName> and <productVersion> for it, include its module in the build, or select another file.");
    }
}
