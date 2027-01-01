package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 1, scenario 6: the message names the option and the variable that can supply what is missing. */
public final class S106NoAddress extends Sample {
    private static final String NO_ADDRESS = "Option endpoint: it is not set.";
    private static final String NO_AUDIENCE = "Option audience: it is not set.";

    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        switch (build) {
            case 1 -> says("found 2 problems", NO_ADDRESS, "PIA_ENDPOINT", NO_AUDIENCE, "PIA_AUDIENCE");
            case 2 -> says("found 1 problem ", NO_ADDRESS, "or the environment variable PIA_ENDPOINT");
            case 3 -> says("found 1 problem ", NO_AUDIENCE, "or the environment variable PIA_AUDIENCE");
            default -> {
                sent("my-product", "1.1.0", "target/bom.json");
                says("(environment variable PIA_ENDPOINT)", "(environment variable PIA_AUDIENCE)");
            }
        }
    }
}
