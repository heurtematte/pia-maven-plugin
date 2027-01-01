package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 7, scenario 4: the parent POM runs the goal only in a profile. Without it, Maven does not load the plugin, which does not even exist in the named version (SC-007). With it, the build fails for this reason. */
public final class S704NotLoaded extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        if (build == 1) {
            says("BUILD SUCCESS");
            nowhere("0-missing/");
            saysNot("SBOM");
        } else {
            says("BUILD FAILURE", "Plugin org.eclipse.csi:pia-maven-plugin:0-missing or one of its dependencies");
        }
    }
}
