package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 5, scenario 6: the root project and a module select the same file, and later two SBOMs have the same name and version. */
public final class S506Twice extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("api/target/bom.json", "api", "1.1.0");
        sbom("engine/target/bom.json", "engine", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        problems(1);
        if (build == 1) {
            matches("\"api/target/bom.json\" and \"api/target/bom.json\" \\(POM org.example:my-product, line \\d+, and"
                    + " POM org.example:api, line \\d+\\): this is the same file");
        } else {
            matches("\"engine/target/bom.json\" and \"api/target/bom.json\" \\(POM org.example:my-product, line \\d+,"
                    + " and POM org.example:api, line \\d+\\): both would be published as \"api\" \"1.1.0\"");
        }
        says("Selected by org.example:my-product and org.example:api.");
    }
}
