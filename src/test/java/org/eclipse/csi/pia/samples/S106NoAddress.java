package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 1, scenario 6: the message names the option and the variable that can supply the address. The
 * host of the address is the audience if nobody has set one, so a token for another audience is not sent. */
public final class S106NoAddress extends Sample {
    private static final String NO_ADDRESS = "Option endpoint: it is not set.";

    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        switch (build) {
            case 1 -> {
                says("found 1 problem ", NO_ADDRESS, "PIA_ENDPOINT");
                saysNot("Option audience");
            }
            case 2 -> says("found 1 problem ", NO_ADDRESS, "or the environment variable PIA_ENDPOINT");
            case 3 ->
                saysInOrder(
                        "  Audience: \"127.0.0.1\" (host of the endpoint)",
                        "Step \"obtain a token\" failed.",
                        "This SBOM was not sent to PIA.",
                        "the token names another audience");
            default -> {
                sent("my-product", "1.1.0", "target/bom.json");
                says("(environment variable PIA_ENDPOINT)", "(environment variable PIA_AUDIENCE)");
            }
        }
    }
}
