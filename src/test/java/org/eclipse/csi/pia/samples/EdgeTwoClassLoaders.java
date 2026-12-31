package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** A module gives the plugin another dependency, so Maven loads the plugin twice. It still publishes once. */
public final class EdgeTwoClassLoaders extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("api/target/bom.json", "api", "1.1.0");
        sbom("engine/target/bom.json", "engine", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        sent("api", "1.1.0", "api/target/bom.json");
        sent("engine", "1.1.0", "engine/target/bom.json");
        int loaders = output().split("Created new class realm plugin>org.eclipse.csi:pia-maven-plugin", -1).length - 1;
        expect(loaders == 2, "Maven has loaded the plugin " + loaders + " times instead of twice");
        saysTimes(1, "Publishing 2 SBOMs to PIA");
    }
}
