package org.eclipse.csi.pia.samples;

import java.io.IOException;
import org.eclipse.csi.pia.mock.MockAnswer;

/** Story 4, scenario 2: an error in PIA (500) or in the service behind it (502). */
public final class S402ServerError extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        mock().answerUploads(
                        build == 1
                                ? MockAnswer.of(500, "{\"detail\": \"Internal Server Error\"}")
                                : MockAnswer.of(502, "{\"detail\": \"Bad Gateway\"}"));
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.1.0", "target/bom.json");
        saysInOrder(
                "Result: unknown.",
                "Category: server error. The server answered with the status " + (build == 1 ? 500 : 502) + ".",
                "Explanation of the server: \"" + (build == 1 ? "Internal Server Error" : "Bad Gateway") + "\"",
                "The service behind PIA may have refused the SBOM (CycloneDX \"1.6\").",
                "The SBOM may have been stored. Publishing it again may duplicate it, and another file under this name"
                        + " and version may replace it.",
                "What to do next: Ask the administrators of PIA, with the request ID, whether the SBOM has been stored.");
        matches("Request: \"[0-9a-f]{16}\"\\.$");
    }
}
