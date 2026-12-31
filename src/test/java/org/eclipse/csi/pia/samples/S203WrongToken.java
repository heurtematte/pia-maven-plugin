package org.eclipse.csi.pia.samples;

import java.io.IOException;
import org.eclipse.csi.pia.mock.Tokens;

/** Story 2, scenario 3: a value that is no signed token for this installation never leaves the job. */
public final class S203WrongToken extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        String token = Tokens.token("other.example.org");
        String wrong = switch (build) {
            case 2 -> token + token.substring(token.lastIndexOf('.')).repeat(2);
            case 3 -> Tokens.jwt("{\"alg\":\"none\"}", "{\"aud\":\"pia.example.org\"}");
            default -> token;
        };
        if (build > 1) {
            secretFile("ci/token", wrong, wrong);
        }
    }

    @Override
    protected void check(int build) {
        says("Step \"obtain a token\" failed.", "This SBOM was not sent to PIA.");
        says(
                switch (build) {
                    case 1 ->
                        "The environment variable PIA_ID_TOKEN: the value is not a token, because it does not have three"
                                + " parts";
                    case 2 -> "The file \"ci/token\": the token is encrypted, and PIA cannot read it.";
                    case 3 -> "The file \"ci/token\": the token is not signed.";
                    default ->
                        "The file \"ci/token\": the token names another audience (expected \"pia.example.org\", but the"
                                + " token names \"other.example.org\").";
                });
        begun(0);
    }
}
