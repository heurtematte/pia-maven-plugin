package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.util.List;
import org.eclipse.csi.pia.mock.MockAnswer;

/** Story 4, scenario 5, and 001, FR-015: the plugin never follows a redirect. */
public final class S405Redirect extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        int status = List.of(302, 307, 308).get(build - 1);
        mock().answerUploads(MockAnswer.redirect(status, forbiddenAddress()));
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.1.0", "target/bom.json");
        saysInOrder(
                "Result: not published.",
                "Category: redirect. The server answered with the status "
                        + List.of(302, 307, 308).get(build - 1) + ".",
                "The server redirects to \"" + forbiddenAddress() + "\". The plugin has not followed it.",
                "What to do next: Check the option <endpoint>.");
    }
}
