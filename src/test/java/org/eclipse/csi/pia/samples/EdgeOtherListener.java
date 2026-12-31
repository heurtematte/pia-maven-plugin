package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** In each project, another plugin puts its own listener in front of the one of this plugin. */
public final class EdgeOtherListener extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("api/target/bom.json", "api", "1.1.0");
        sbom("engine/target/bom.json", "engine", "1.1.0");
        property("other.repository", SetupRepositories.central(target()).toUri().toString());
    }

    @Override
    protected void check(int build) throws IOException {
        sent("api", "1.1.0", "api/target/bom.json");
        sent("engine", "1.1.0", "engine/target/bom.json");
        sent("my-product", "1.1.0", "target/bom.json");
        saysTimes(1, "Publishing 3 SBOMs to PIA");
        saysTimes(3, "The listener of another plugin hands on: sessionEnded");
    }
}
