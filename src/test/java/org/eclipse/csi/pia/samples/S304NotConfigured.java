package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 3, scenario 4: a direct call publishes nothing if no POM names the plugin, although the job could. */
public final class S304NotConfigured extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) {
        says(
                "No SBOM was sent. The plugin found 1 problem before it obtained a token:",
                "no POM of this build configures the plugin",
                "<endpoint>",
                "<pluginManagement>");
        saysNot("<audience>"); // The host of the address is enough, see FR-006.
    }
}
