package org.eclipse.csi.pia.samples;

import java.io.IOException;
import org.eclipse.csi.pia.mock.MockAnswer;

/** 001-FC-11: the audience belongs to another installation than the address. */
public final class Spec001Fc11AudienceNamesAnotherHost extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        // The mock itself refuses this audience, as the installation of the address would do.
        mock().answerUploads(MockAnswer.of(200, "{\"polling_url\": \"https://sbom.example.org/1\"}"));
    }

    @Override
    protected void check(int build) throws IOException {
        tokenRequests(1);
        sent("my-product", "1.1.0", "target/bom.json");
        matches("^\\[WARNING\\] The audience \"https://pia\\.example\\.org\" names another host than the address"
                + " http://127\\.0\\.0\\.1:\\d+/");
        saysInOrder(
                "  Address:  http://127.0.0.1:",
                "  Audience: \"https://pia.example.org\"",
                "names another host",
                "Sending");
    }
}
