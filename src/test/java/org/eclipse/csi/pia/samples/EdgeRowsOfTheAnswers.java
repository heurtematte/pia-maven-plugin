package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.util.List;
import org.eclipse.csi.pia.mock.MockAnswer;

/** SC-003: the rows of the table in FR-025 that no other sample shows. */
public final class EdgeRowsOfTheAnswers extends Sample {
    private static final List<Integer> STATUS = List.of(400, 403, 404, 407, 503, 202, 204);

    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        int status = STATUS.get(build - 1);
        mock().answerUploads(MockAnswer.of(status, status == 204 ? "" : "{\"detail\": \"some words\"}"));
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.1.0", "target/bom.json");
        int status = STATUS.get(build - 1);
        String category = status >= 500
                ? "server error"
                : status >= 400 ? "refusal by PIA, the service behind it or a server in between" : "unexpected answer";
        boolean unknown = status >= 500 || status < 300;
        saysInOrder(
                "Result: " + (unknown ? "unknown" : "not published") + ".",
                "Category: " + category + ". The server answered with the status " + status + ".",
                "What to do next: " + (unknown ? "Ask the administrators of PIA" : "Read the explanation."));
        if (unknown) {
            says("The SBOM may have been stored.");
        } else {
            saysNot("may have been stored");
        }
    }
}
