package org.eclipse.csi.pia.samples;

import java.io.IOException;
import org.eclipse.csi.pia.mock.MockAnswer;

/** Story 5, scenario 9: PIA accepts the first of three SBOMs and refuses the second. */
public final class S509SecondRefused extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("api/target/bom.json", "api", "1.1.0");
        sbom("engine/target/bom.json", "engine", "1.1.0");
        sbom("tck/target/bom.json", "tck", "1.1.0");
        mock().answerUploads(
                        MockAnswer.of(200, "{\"polling_url\": \"https://sbom.example.org/x\"}"),
                        MockAnswer.of(401, "{}"));
    }

    @Override
    protected void check(int build) throws IOException {
        sent("api", "1.1.0", "api/target/bom.json");
        sent("engine", "1.1.0", "engine/target/bom.json");
        saysInOrder(
                "\"api/target/bom.json\", \"api\" \"1.1.0\": accepted",
                "\"engine/target/bom.json\", \"engine\" \"1.1.0\": not published",
                "\"tck/target/bom.json\", \"tck\" \"1.1.0\": not attempted",
                "A new run sends the accepted SBOMs again.");
    }
}
