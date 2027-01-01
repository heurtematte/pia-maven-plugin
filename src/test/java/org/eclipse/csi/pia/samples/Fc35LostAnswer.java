package org.eclipse.csi.pia.samples;

import java.io.IOException;
import org.eclipse.csi.pia.mock.MockAnswer;

/** FC-35: the answer of PIA is lost. Whoever wants to publish again has to know what this can do. */
public final class Fc35LostAnswer extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        mock().answerUploads(MockAnswer.cutAfterTheRequest());
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.1.0", "target/bom.json");
        saysInOrder(
                "\"my-product\" \"1.1.0\". Result: unknown.",
                "The SBOM may have been stored. Publishing it again may duplicate it, and another file under this name"
                        + " and version may replace it.",
                "To publish again, send the same file.");
    }
}
