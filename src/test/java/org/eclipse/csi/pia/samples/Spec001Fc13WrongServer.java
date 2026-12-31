package org.eclipse.csi.pia.samples;

import java.io.IOException;
import org.eclipse.csi.pia.mock.MockAnswer;

/** 001-FC-13: the first of two SBOMs goes to a server that is not PIA. It gets one token and not a second one. */
public final class Spec001Fc13WrongServer extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("sbom/a.json", "a", "1.1.0");
        sbom("sbom/b.json", "b", "1.1.0");
        mock().answerUploads(MockAnswer.of(404, "<html>Not Found</html>").header("X-Request-ID", null));
    }

    @Override
    protected void check(int build) throws IOException {
        sent("a", "1.1.0", "sbom/a.json");
        tokenRequests(1);
        saysInOrder(
                "The answer has no request ID, so it may come from another server, such as a proxy.",
                "The address " + address() + " has received the token or may have received it.",
                "\"b\" \"1.1.0\": not attempted");
    }
}
