package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 5, scenario 10: only a module that selects its own SBOM is built, in its folder and with -pl. */
public final class S510ModuleAlone extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("api/target/bom.json", "api", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        sent("api", "1.1.0", "api/target/bom.json");
        String reason = build == 1
                ? "org.example:api is a module of another project (\"../pom.xml\")"
                : "this build leaves out org.example:my-product";
        says("The list of the root project does not count, because " + reason
                + ". Only what a module selects in its own POM counts.");
        nowhere("\"Whole Product\"");
    }
}
