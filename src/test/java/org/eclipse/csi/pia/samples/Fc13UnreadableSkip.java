package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** FC-13: three SBOMs are selected, and nobody can tell whether one of them is meant to be skipped. */
public final class Fc13UnreadableSkip extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("api/target/bom.json", "api", "1.1.0");
        sbom("engine/target/bom.json", "engine", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        if (build == 2) {
            sent("api", "1.1.0", "api/target/bom.json");
            sent("engine", "1.1.0", "engine/target/bom.json");
            sent("my-product", "1.1.0", "target/bom.json");
            return;
        }
        problems(1);
        matches("Option skip \\(POM org.example:engine, line \\d+\\): it uses a property that has no value\\.");
    }
}
