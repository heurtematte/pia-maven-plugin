package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.util.Locale;
import org.eclipse.csi.pia.mock.MockAnswer;

/** Story 4, scenario 7 (FR-029): a server that wants to write commands and other lines into the log, or repeats the token. The base class looks for all of them after each build. */
public final class S407HostileText extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        mock().answerUploads(
                        switch (build) {
                            // JSON escapes, so that the plugin itself turns them into line breaks and control
                            // characters.
                            case 1 ->
                                MockAnswer.of(
                                        400,
                                        "{\"detail\": \"No\\n::error::x\\n::add-mask::x\\n##[error]x\\u001b[31m\\u202e\\n[INFO]"
                                                + " BUILD SUCCESS " + "x".repeat(30_000) + "\"}");
                            case 2 ->
                                MockAnswer.quoting(
                                        400,
                                        token -> "{\"detail\": \"Bearer " + token.toUpperCase(Locale.ROOT) + " and "
                                                + token.replace(".", "%2E") + "\"}");
                            case 3 ->
                                MockAnswer.of(500, "{}")
                                        .header(
                                                "X-Request-ID",
                                                "::add-mask::" + token().substring(0, 40) + " ##[error]");
                            // HTTP allows no space in the name of a header. The JDK repeats the name in its exception.
                            default ->
                                MockAnswer.of(200, "{\"polling_url\": \"https://sbom.example.org/x\"}")
                                        .header("X-Bad " + token(), "y");
                        });
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.1.0", "target/bom.json");
        switch (build) {
            case 1 -> {
                says("Explanation of the server: \"No", "(cut, it has 30");
                saysNot("\n[INFO] BUILD SUCCESS"); // It stands inside of the quotes, not at the beginning of a line.
            }
            case 2 -> says("Explanation of the server: not shown, because it repeats a part of the token");
            case 3 ->
                says("Request: not shown, because it repeats a part of the token. PIA uses another form, so the answer"
                        + " may come from another server");
            default -> {
                says(
                        "Result: unknown.",
                        "There is no complete answer: the connection was lost before the answer was complete.");
                expect(
                        !output().toLowerCase(Locale.ROOT).contains(token().toLowerCase(Locale.ROOT)),
                        "the output contains the name of the header");
            }
        }
    }
}
