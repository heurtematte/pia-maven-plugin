package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** SEC-018a: {@code ${env.PIA_ID_TOKEN}} in the place of a name puts the token itself into the option. */
public final class Sec018aTokenInAnOption extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) {
        problems(build == 3 ? 2 : 1);
        if (build != 2) {
            says("Option tokenSource (POM org.example:my-product, line ");
        }
        if (build != 1) {
            says("Option audience (POM org.example:my-product, line ");
        }
        says("Maven may already have printed it", "stays valid until it expires", "administrators of PIA");
        begun(0);
    }
}
