package org.eclipse.csi.pia.samples;

import java.io.IOException;
import org.eclipse.csi.pia.mock.MockAnswer;

/** SEC-018a, second part: a server that is not PIA has received a request with a token. The message says whom to tell. */
public final class Sec018aWrongServer extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        mock().answerUploads(
                        build == 1
                                ? MockAnswer.redirect(302, "https://login.example.org/")
                                        .header("X-Request-ID", null)
                                : MockAnswer.of(403, "<html>Forbidden</html>").header("X-Request-ID", "4711"));
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.1.0", "target/bom.json");
        saysInOrder(
                "may come from another server, such as a proxy.",
                "The address " + address() + " has received the token or may have received it. The token stays valid"
                        + " until it expires. If this is not the address of your PIA installation, tell the"
                        + " administrators of PIA. They can see what was uploaded for the project.");
    }
}
