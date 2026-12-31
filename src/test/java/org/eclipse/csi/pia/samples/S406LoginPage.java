package org.eclipse.csi.pia.samples;

import java.io.IOException;
import org.eclipse.csi.pia.mock.MockAnswer;

/** Story 4, scenario 6: a success that does not look like one of PIA, such as a login page or a JSON text without the address. */
public final class S406LoginPage extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        mock().answerUploads(
                        build == 1
                                ? MockAnswer.of(200, "<html><body>Please log in</body></html>")
                                        .header("Content-Type", "text/html")
                                        .header("X-Request-ID", null)
                                : MockAnswer.of(200, "{\"status\": \"ok\"}"));
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.1.0", "target/bom.json");
        saysInOrder(
                "Result: unknown.",
                "Category: unexpected answer. The server answered with the status 200.",
                build == 1
                        ? "The answer has no request ID, so it may come from another server, such as a proxy."
                        : "Request:",
                "The SBOM may have been stored. Publishing it again may duplicate it, and another file under this name"
                        + " and version may replace it.",
                "What to do next: "
                        + (build == 1
                                ? "First check the option <endpoint>. If it is right, ask the administrators of PIA whether"
                                : "Ask the administrators of PIA, with the request ID, whether"));
        nowhere("Accepted by PIA", ": accepted");
    }
}
