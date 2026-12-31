package org.eclipse.csi.pia.samples;

import java.io.IOException;
import org.eclipse.csi.pia.mock.MockAnswer;

/**
 * Story 2, scenario 6: no log contains the token or the credential, whatever happens. The server repeats the token where
 * it can. The base class searches the complete output.
 */
public final class S206DetailedLogs extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        if (build == 2 || build == 5) {
            mock().answerUploads(MockAnswer.quoting(500, token -> "{\"detail\": \"Wrong: Bearer " + token + "\"}"));
        } else if (build == 3) {
            mock().answerTokenRequests(
                            MockAnswer.of(403, "{\"value\": \"throwaway-credential-of-the-token-requests\"}"));
        }
    }

    @Override
    protected void check(int build) throws IOException {
        tokenRequests(1);
        if (build == 3) {
            says("The token service 127.0.0.1: it refuses the request (status 403).");
        } else {
            sent("my-product", "1.1.0", "target/bom.json");
            says(build == 2 || build == 5 ? "because it repeats a part of the token" : "Accepted by PIA");
        }
        boolean detailed = output().contains("[DEBUG] Step: obtain a token for SBOM 1 of 1");
        if (detailed != build <= 3 || detailed != output().contains("[DEBUG]")) {
            problem("the steps stand in the wrong log");
        }
        if (detailed && build != 3 && !output().contains("[DEBUG] Step: send ")) {
            problem("the size is missing in the detailed log");
        }
    }
}
