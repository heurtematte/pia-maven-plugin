package org.eclipse.csi.pia.samples;

import java.io.IOException;
import org.eclipse.csi.pia.mock.MockAnswer;

/** FC-40: the first upload may have arrived, so the other value of the flag in the second one is only a request. */
public final class Fc40OtherFlag extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.0.1");
        if (build == 1) {
            mock().answerUploads(MockAnswer.cutAfterTheRequest());
        }
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.0.1", build == 1, "target/bom.json");
        if (build == 1) {
            says("Result: unknown.", "The SBOM may have been stored.");
        } else {
            says("Asks PIA not to mark it as the latest version");
            saysTimes(1, "latest");
        }
    }
}
