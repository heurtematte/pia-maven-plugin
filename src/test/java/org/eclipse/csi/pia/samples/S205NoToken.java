package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 2, scenario 5: without a token there is no publication, and the plugin tries no second way. */
public final class S205NoToken extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        write("ci/empty", "\n");
    }

    @Override
    protected void check(int build) {
        says("Step \"obtain a token\" failed.", "\"target/bom.json\", \"my-product\" \"1.1.0\": not published");
        switch (build) {
            case 1 ->
                says(
                        "The environment variable PIA_ID_TOKEN: it is missing or empty, and the CI platform offers no"
                                + " request for a token to this job.",
                        "id-token: write",
                        "enable-openid-connect: true",
                        "only to the publication job");
            case 2 ->
                says(
                        "requested from the CI platform, but this job may not request a token",
                        "A request to the CI platform: this job may not request a token.",
                        "id-token: write");
            case 3, 4 ->
                says("The environment variable MY_TOKEN: it is missing or empty.", "id_tokens", "withCredentials");
            case 5 -> says("The file \"ci/missing\": it does not exist.", "Create the file in the same job");
            default -> says("The file \"ci/empty\": it is empty.", "Create the file in the same job");
        }
        tokenRequests(0);
        begun(0);
    }
}
