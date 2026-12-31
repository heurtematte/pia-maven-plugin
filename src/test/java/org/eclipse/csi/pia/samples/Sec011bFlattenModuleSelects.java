package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** SEC-011b: the Flatten Maven Plugin replaces every POM during the build, and a module selects its own SBOM. */
public final class Sec011bFlattenModuleSelects extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("api/target/bom.json", "api", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        sent("Whole Product", "1.1.0", "target/bom.json");
        sent("api", "1.1.0", "api/target/bom.json");
        says("Generating flattened POM of project org.example:api:pom:1.1.0");
    }
}
