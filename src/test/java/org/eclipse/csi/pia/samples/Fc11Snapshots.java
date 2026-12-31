package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** FC-11: a parent POM uses a value that only the skip option of the Maven Deploy Plugin accepts. */
public final class Fc11Snapshots extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("my-product/target/bom.json", "my-product", "1.1.0-SNAPSHOT");
    }

    @Override
    protected void check(int build) {
        problems(1);
        matches("Option skip \\(POM org.example:parent, line \\d+\\): the value \"snapshots\" is not valid\\.");
        says("Use true or false. The option skipSnapshots leaves out SNAPSHOT versions.");
    }
}
