package org.eclipse.csi.pia.samples;

import java.io.IOException;
import org.eclipse.csi.pia.mock.MockAnswer;

/** FC-39: the service behind PIA refuses an SBOM, but creates its version as the latest one. A corrected SBOM does not remove this mark. */
public final class Fc39ServiceBehindPiaRefuses extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.0.1", build == 1 ? "1.6" : "1.5");
        if (build == 1) {
            mock().answerUploads(MockAnswer.of(400, "{\"detail\": \"The uploaded BOM is invalid\"}"));
        }
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.0.1", build == 1, "target/bom.json");
        String mark = "The service behind PIA may have refused the SBOM (CycloneDX \"1.6\"). In this case, it may have"
                + " created the version all the same, without an SBOM and marked as the latest one. Publishing again"
                + " does not remove this mark.";
        if (build == 1) {
            says("Explanation of the server: \"The uploaded BOM is invalid\"", mark);
        } else {
            says("Asks PIA not to mark it as the latest version", "Accepted by PIA");
            saysNot("The service behind PIA");
        }
    }
}
