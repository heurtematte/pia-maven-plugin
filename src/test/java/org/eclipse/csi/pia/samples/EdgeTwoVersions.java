package org.eclipse.csi.pia.samples;

import java.io.IOException;
import org.eclipse.csi.pia.project.Examples;

/** Two modules use different versions of the plugin. Nothing is published, and the build succeeds only if it skips the publication. */
public final class EdgeTwoVersions extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("api/target/bom.json", "api", "1.1.0");
        sbom("engine/target/bom.json", "engine", "1.1.0");
        property("other.version", Examples.pluginVersion());
        property("other.repository", SetupRepositories.central(target()).toUri().toString());
    }

    @Override
    protected void check(int build) throws IOException {
        String other = Examples.pluginVersion();
        says("--- pia:" + other + ":publish-sbom (default) @ engine ---");
        if (build == 1) {
            problems(1);
            says(
                    "Plugin: this build uses several versions of it: ",
                    other + " in org.example:engine",
                    " in org.example:api, org.example:my-product",
                    "Use the same version in all projects.");
        } else {
            saysTimes(3, "The publication of SBOMs is skipped: the option skip is on (command line).");
        }
    }
}
