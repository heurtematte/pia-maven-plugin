package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 5, scenario 3: the root project names its own SBOM, and a module selects one without a name. In the last build, a module only sets a name, and the root project selects its SBOM. */
public final class S503NameOfTheRoot extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("api/target/bom.json", "api", "1.1.0");
        sbom("other/engine/target/bom.json", "engine", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        if (build == 3) {
            sent("engine", "1.1.0", "other/engine/target/bom.json");
            says("Product \"engine\" (artifactId of org.example:engine)");
            return;
        }
        // The entry of the root project asks for latest=false in both builds. A module inherits only the option.
        sent("Whole Product", "1.1.0", false, "target/bom.json");
        sent("api", "1.1.0", build == 1, "api/target/bom.json");
        says("Product \"api\" (artifactId of org.example:api)");
    }
}
