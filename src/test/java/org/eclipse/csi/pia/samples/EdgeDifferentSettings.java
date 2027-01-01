package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** The modules that select an SBOM have different settings for the connection. The goal does not run in another module, which has a wrong value of skip. */
public final class EdgeDifferentSettings extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("api/target/bom.json", "api", "1.1.0");
        sbom("engine/target/bom.json", "engine", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        if (build == 2) {
            sent("api", "1.1.0", "api/target/bom.json");
            sent("engine", "1.1.0", "engine/target/bom.json");
            return;
        }
        problems(3);
        matches("Option audience: .*org.example:api.*org.example:engine");
        matches("Option answerTimeoutSeconds: .*org.example:api.*org.example:engine");
        matches("Option skip \\(POM org.example:tck, line \\d+\\): ");
        saysNot("other.example.org");
    }
}
