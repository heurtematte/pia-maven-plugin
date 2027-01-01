package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.eclipse.csi.pia.mock.MockAnswer;

/** FC-37: PIA refuses the second of three SBOMs, and the job runs again after the correction. */
public final class Fc37RunAgain extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        for (String each : List.of("a", "b", "c")) {
            sbom("sbom/" + each + ".json", each, "1.1.0");
        }
        if (build == 1) {
            mock().answerUploads(
                            MockAnswer.of(200, "{\"polling_url\": \"https://sbom.example.org/x\"}"),
                            MockAnswer.of(400, "{}"));
        }
    }

    @Override
    protected void check(int build) throws IOException {
        sent("a", "1.1.0", "sbom/a.json");
        sent("b", "1.1.0", "sbom/b.json");
        if (build == 1) {
            saysInOrder(
                    "\"a\" \"1.1.0\": accepted",
                    "\"b\" \"1.1.0\": not published",
                    "\"c\" \"1.1.0\": not attempted",
                    "A new run sends the accepted SBOMs again.");
            write("first-run.txt", checksum());
            return;
        }
        sent("c", "1.1.0", "sbom/c.json");
        saysInOrder("\"a\" \"1.1.0\": accepted", "\"b\" \"1.1.0\": accepted", "\"c\" \"1.1.0\": accepted");
        saysNot("A new run");
        expect(
                Files.readString(folder().resolve("first-run.txt")).equals(checksum()),
                "the checksum of the first SBOM has changed");
    }

    /** What the overview says about the first SBOM. */
    private String checksum() {
        Matcher checksum = Pattern.compile("SHA-256 ([0-9a-f]{64})").matcher(messages());
        return checksum.find() ? checksum.group(1) : "none in build " + output().length();
    }
}
