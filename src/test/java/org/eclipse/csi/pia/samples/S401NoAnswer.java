package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.time.Duration;
import org.eclipse.csi.pia.mock.MockAnswer;

/** Story 4, scenario 1 (FR-023, SC-004): without a complete answer, nobody knows whether PIA has the SBOM. */
public final class S401NoAnswer extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("sbom/a.json", "a", "1.1.0");
        sbom("sbom/b.json", "b", "1.1.0");
        mock().answerUploads(
                        switch (build) {
                            case 1 -> MockAnswer.of(200, "{}").after(Duration.ofSeconds(5));
                            case 2 -> MockAnswer.cutAfter(100);
                            default -> MockAnswer.cutAfterTheRequest();
                        });
    }

    @Override
    protected void check(int build) throws IOException {
        if (build != 2) {
            sent("a", "1.1.0", "sbom/a.json");
        }
        begun(1);
        saysInOrder(
                "Sending SBOM 1 of 2: \"a\" \"1.1.0\"",
                "Step \"send the SBOM to PIA\" failed.",
                "Result: unknown.",
                "Category: transport error. There is no complete answer: "
                        + (build == 1
                                ? "there was no complete answer within the time limit."
                                : "the connection was lost before the answer was complete."),
                "The SBOM may have been stored. Publishing it again may duplicate it, and another file under this name"
                        + " and version may replace it.",
                "What to do next: Ask the administrators of PIA whether the SBOM has been stored.",
                "\"a\" \"1.1.0\": unknown",
                "\"b\" \"1.1.0\": not attempted");
        saysNot("Request:", "The plugin has tried", "No server has received the token");
    }
}
