package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.time.Duration;
import org.eclipse.csi.pia.mock.MockAnswer;

/** 001-FC-14: a wrong server takes the request and never answers. */
public final class Spec001Fc14WrongServerNeverAnswers extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        mock().answerUploads(MockAnswer.of(200, "{}").after(Duration.ofSeconds(5)));
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.1.0", "target/bom.json");
        tokenRequests(1);
        saysTimes(1, "Sending SBOM");
        says("The address " + address()
                + " has received the token or may have received it. The token stays valid until it"
                + " expires. If this is not the address of your PIA installation, tell the administrators of PIA.");
    }
}
