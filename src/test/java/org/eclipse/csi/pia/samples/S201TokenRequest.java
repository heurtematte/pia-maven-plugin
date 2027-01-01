package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.util.List;
import org.eclipse.csi.pia.mock.MockAnswer;
import org.eclipse.csi.pia.mock.MockPia;

/** Story 2, scenario 1: the plugin requests a new token for each SBOM, and only when it is the turn of this SBOM. */
public final class S201TokenRequest extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("sbom/server.json", "my-server", "1.1.0");
        sbom("sbom/client.json", "my-client", "1.1.0");
        if (build == 2) {
            mock().answerUploads(MockAnswer.of(422, "{\"detail\": \"No\"}"));
        }
    }

    @Override
    protected void check(int build) throws IOException {
        says("  Token:    requested from the CI platform, a new one for each SBOM");
        sent("my-server", "1.1.0", "sbom/server.json");
        if (build == 2) { // The second token would have been obtained too early.
            tokenRequests(1);
            return;
        }
        sent("my-client", "1.1.0", "sbom/client.json");
        tokenRequests(2);
        List<String> audiences = mock().tokenRequests().stream()
                .map(MockPia.TokenRequest::audience)
                .toList();
        if (!audiences.equals(List.of("pia.example.org", "pia.example.org"))) {
            problem("tokens were requested for " + audiences);
        }
        if (mock().tokenRequests()
                .get(0)
                .token()
                .equals(mock().tokenRequests().get(1).token())) {
            problem("both SBOMs were sent with the same token");
        }
    }
}
