package org.eclipse.csi.pia.samples;

import java.io.IOException;
import org.eclipse.csi.pia.mock.Tokens;

/** Edge cases of 001: several ways at the same time, several audiences, a line break, one token for two SBOMs. */
public final class EdgeTokenSources extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("sbom/server.json", "my-server", "1.1.0");
        sbom("sbom/client.json", "my-client", "1.1.0");
        if (build == 2) {
            String token = Tokens.token("other.example.org", "pia.example.org");
            secretFile("ci/token", token + "\r\n", token);
        }
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-server", "1.1.0", "sbom/server.json");
        sent("my-client", "1.1.0", "sbom/client.json");
        tokenRequests(build == 1 ? 2 : 0);
        saysTimes(
                build == 1 ? 1 : 0,
                "The environment variable PIA_ID_TOKEN is not used, because the plugin requests the token.");
        if (build != 1
                && !mock().uploads()
                        .get(0)
                        .token()
                        .equals(mock().uploads().get(1).token())) {
            problem("the uploads contain different tokens");
        }
    }
}
