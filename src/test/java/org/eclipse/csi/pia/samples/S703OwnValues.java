package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 7, scenario 3: the values of the project come before those of its parent POM (FR-010). In build 2, the parent POM sets all of its values inside an execution. */
public final class S703OwnValues extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("execution/target/bom.json", "my-product", "1.1.0");
        property("mock.port", address().replaceAll(".*:(\\d+)/.*", "$1"));
    }

    @Override
    protected void check(int build) throws IOException {
        sent("Own Name", "1.1.0", build == 1 ? "target/bom.json" : "execution/target/bom.json");
        matches("Address: .* \\(POM org.example:my-product, line \\d+\\)");
        saysNot("Shared Parent", "is ignored");
    }
}
