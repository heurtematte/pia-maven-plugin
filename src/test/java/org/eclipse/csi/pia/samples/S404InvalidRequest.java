package org.eclipse.csi.pia.samples;

import java.io.IOException;
import org.eclipse.csi.pia.mock.MockAnswer;

/** Story 4, scenario 4: PIA finds the request invalid. This is no question of rights. */
public final class S404InvalidRequest extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        mock().answerUploads(MockAnswer.of(
                422,
                "{\"detail\": [{\"type\": \"value_error\", \"loc\": [\"body\", \"product_version\"], "
                        + "\"msg\": \"Value error, unknown version\", \"input\": \"1.1.0\"}]}"));
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.1.0", "target/bom.json");
        saysInOrder(
                "Result: not published.",
                "Category: invalid request. The server answered with the status 422.",
                "Explanation of the server: \"body.product_version: Value error, unknown version\"",
                "What to do next: Correct the value that the explanation names.");
        saysNot("authorization", "Possible causes", "may have been stored", "The service behind PIA");
    }
}
