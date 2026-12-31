package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.time.Duration;
import org.eclipse.csi.pia.mock.MockAnswer;

/** 001, FR-015: a request for a token is repeated only if this can help. The message names the host and the status. */
public final class EdgeTokenService extends Sample {
    private static final String TEXT = "a text of the token service";

    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        MockAnswer late = MockAnswer.of(200, "{}").after(Duration.ofSeconds(3));
        switch (build) {
            case 1 -> mock().answerTokenRequests(MockAnswer.of(503, TEXT));
            case 2 -> mock().answerTokenRequests(late, late, late);
            case 3 -> {} // The token service answers at once.
            case 4 -> mock().answerTokenRequests(MockAnswer.of(403, TEXT));
            default ->
                mock().answerTokenRequests(MockAnswer.redirect(302, "http://127.0.0.1:1/" + TEXT.replace(' ', '-')));
        }
    }

    @Override
    protected void check(int build) throws IOException {
        nowhere(TEXT, TEXT.replace(' ', '-'));
        String service = "The token service 127.0.0.1: ";
        switch (build) {
            case 1 -> {
                sent("my-product", "1.1.0", "target/bom.json");
                tokenRequests(2);
            }
            case 2 -> {
                says(service + "it has given no usable answer (no complete answer after 3 attempts).");
                tokenRequests(3);
            }
            case 3 -> {
                sent("my-product", "1.1.0", "target/bom.json");
                tokenRequests(1);
            }
            case 4 -> {
                says(service + "it refuses the request (status 403).");
                tokenRequests(1);
            }
            default -> {
                says(service + "it answers with a redirect, which the plugin has not followed (status 302).");
                tokenRequests(1);
            }
        }
    }
}
