package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** FC-29, and Story 7, scenario 9: the documented parent POM with the values true, false, 0 and no of its variable, and without a value. Only the first one publishes. The others do not load the plugin. */
public final class Fc29VariableValues extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        if (build == 1) {
            sent("my-product", "1.1.0", "target/bom.json");
        } else {
            says("BUILD SUCCESS");
            nowhere(":publish-sbom", "class realm plugin>org.eclipse.csi");
        }
    }
}
