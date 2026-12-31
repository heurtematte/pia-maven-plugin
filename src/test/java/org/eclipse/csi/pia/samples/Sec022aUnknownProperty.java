package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** SEC-022a: nobody would notice a wrong name of a property, because Maven says nothing about it. */
public final class Sec022aUnknownProperty extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("product/target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        if (build == 1) {
            says("BUILD SUCCESS");
            return;
        }
        sent("my-product", "1.1.0", false, "product/target/bom.json");
        saysTimes(3, "[WARNING] Property pia.");
        matches("^\\[WARNING\\] Property pia\\.dryrun \\(settings\\.xml, profile ci\\): .*pia\\.dryRun");
        matches("^\\[WARNING\\] Property pia\\.endpoint \\(POM org\\.example:my-product, line \\d+\\): .*<endpoint>");
        matches(
                "^\\[WARNING\\] Property pia\\.skpi \\(POM org\\.example:company-of-sec-022a, line \\d+\\): .*pia\\.skip");
        saysInOrder("Property pia.skpi", "Publishing 1 SBOM to PIA");
    }
}
