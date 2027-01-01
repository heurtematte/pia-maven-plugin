package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 5, scenario 12: the SBOM of a module that skips the publication is left out, also if this build leaves out the module or if the SBOM does not exist. */
public final class S512ModuleSkips extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("api/target/bom.json", "api", "1.1.0");
        sbom("engine/target/bom.json", "engine", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        sent("engine", "1.1.0", "engine/target/bom.json");
        String file = build == 3 ? "api/target/never-created.json" : "api/target/bom.json";
        matches("Left out \\(skip, POM org.example:api, line \\d+\\): \"" + file + "\"$");
        matches("^\\[INFO\\]   \"" + file + "\".*: left out \\(skip, POM org.example:api, line \\d+\\)$");
        says("Publishing 1 SBOM to PIA");
    }
}
