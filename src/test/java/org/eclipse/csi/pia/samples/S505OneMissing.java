package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 5, scenario 5: one of two selected SBOMs is missing, and later malformed. */
public final class S505OneMissing extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("api/target/bom.json", "api", "1.1.0");
        if (build == 2) {
            write("engine/target/bom.json", "{ \"bomFormat\": ");
        }
    }

    @Override
    protected void check(int build) throws IOException {
        problems(1);
        matches("\"engine/target/bom.json\" \\(POM org.example:my-product, line \\d+\\): ");
        saysNot("\"api/target/bom.json\" (");
    }
}
