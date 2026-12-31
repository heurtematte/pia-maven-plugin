package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 6, scenario 3: a dry run that succeeds says what it cannot know. */
public final class S603NotChecked extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        saysInOrder(
                "Dry run: this would publish 1 SBOM to PIA",
                "Dry run: nothing was sent, and no token was obtained.",
                "Not checked: whether PIA accepts the identity, whether the products are registered,",
                "and whether PIA can be reached.",
                "BUILD SUCCESS");
    }
}
