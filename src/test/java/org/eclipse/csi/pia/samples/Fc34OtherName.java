package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** FC-34: the second repository sets another name in its own list. Both use the property revision and the Flatten Maven Plugin. */
public final class Fc34OtherName extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        String version = build <= 3 ? "1.0.0" : "1.1.0";
        sbom("first/api/target/bom.json", "api", version);
        sbom("second/api/target/bom.json", "api", version);
    }

    @Override
    protected void check(int build) throws IOException {
        String version = build <= 3 ? "1.0.0" : "1.1.0";
        boolean second = build == 2 || build == 5;
        sent(second ? "second-api" : "api", version, (second ? "second" : "first") + "/api/target/bom.json");
        says("Generating flattened POM of project org.example." + (second ? "second" : "first") + ":api:pom:"
                + version);
    }
}
