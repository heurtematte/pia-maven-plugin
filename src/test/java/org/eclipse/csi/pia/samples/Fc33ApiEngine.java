package org.eclipse.csi.pia.samples;

import java.io.IOException;
import org.eclipse.csi.pia.mock.MockAnswer;

/** FC-33: PIA accepts one module of the second repository and refuses the other one, which is not registered. */
public final class Fc33ApiEngine extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("second/api/target/bom.json", "api", "1.0.0");
        sbom("second/engine/target/bom.json", "engine", "1.0.0");
        mock().answerUploads(
                        MockAnswer.of(200, "{\"polling_url\": \"https://sbom.example.org/x\"}"),
                        MockAnswer.of(401, "{}"));
    }

    @Override
    protected void check(int build) throws IOException {
        sent("api", "1.0.0", "second/api/target/bom.json");
        sent("engine", "1.0.0", "second/engine/target/bom.json");
        saysInOrder(
                "no product is registered under exactly the name \"engine\"",
                "\"api/target/bom.json\", \"api\" \"1.0.0\": accepted",
                "\"engine/target/bom.json\", \"engine\" \"1.0.0\": not published",
                "A new run sends the accepted SBOMs again.");
    }
}
