package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 7, scenario 2: the parent POM configures the plugin, and the project only enables it. */
public final class S702OneSetting extends Sample {
    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.1.0", "target/bom.json");
        matches("Address: .* \\(POM org.example:growing-parent, line \\d+\\)");
        saysNot("is ignored");
    }
}
