package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 5, scenario 11: only a module that inherits the list of the root project is built, in its folder and with -pl. */
public final class S511ModuleInherits extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("api/target/bom.json", "api", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        problems(1);
        String reason = build == 1
                ? "org.example:api is a module of another project (\"../pom.xml\")"
                : "this build leaves out org.example:my-product";
        says(
                "This project selects no SBOM itself.",
                "Option sboms: no module of this build selects an SBOM in its own POM, and the list of the root project"
                        + " does not count, because " + reason + ".",
                "start Maven in the folder of the root project",
                "Or write <sboms><sbom><file>target/bom.json</file></sbom></sboms> into the POM of the module.");
    }
}
