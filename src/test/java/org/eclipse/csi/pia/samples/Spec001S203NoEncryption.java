package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** 001, Story 2, scenario 3: nothing secret travels without encryption, neither to PIA nor to the token service. */
public final class Spec001S203NoEncryption extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) {
        // For an address of this machine, the message also names the option for tests.
        String problem = build == 1 || build == 3
                ? "it has to begin with https://, because the token must not be sent without encryption"
                : "it has to begin with https://. For a test with a server on the same machine, the option"
                        + " allowHttpOnLoopback allows http://";
        if (build <= 2) {
            problems(1);
            says("Option endpoint (environment variable PIA_ENDPOINT): " + problem);
        } else {
            says("The variable ACTIONS_ID_TOKEN_REQUEST_URL: the address in it cannot be used (" + problem + ").");
        }
        tokenRequests(0);
        begun(0);
    }
}
