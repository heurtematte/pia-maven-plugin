package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** SEC-011c: the Flatten Maven Plugin replaces the POM of a module that is started alone. The parent POM names one module with a property. */
public final class Sec011cModuleAlone extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("api/target/bom.json", "api", "1.1.0");
        sbom("parts/engine/target/bom.json", "engine", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        problems(1);
        String module = build <= 2 ? "api" : "engine";
        says(
                "Generating flattened POM of project org.example:" + module + ":pom:1.1.0",
                "no module of this build selects an SBOM in its own POM, and the list of the root project does not"
                        + " count, because "
                        + switch (build) {
                            case 1 -> "org.example:api is a module of another project (\"../pom.xml\").";
                            case 3 -> "org.example:engine is a module of another project (\"../../pom.xml\").";
                            default -> "this build leaves out org.example:my-product.";
                        });
    }
}
