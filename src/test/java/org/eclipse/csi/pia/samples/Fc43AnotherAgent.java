package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import org.eclipse.csi.pia.mock.MockAnswer;
import org.eclipse.csi.pia.project.Examples;
import org.eclipse.csi.pia.project.Examples.Platform;

/** FC-43: the answer of PIA is lost, and the workflow for a staged release runs again on another agent. It sends the same file and shows the same checksum. */
public final class Fc43AnotherAgent extends StagedSample {
    private static List<String> checksums(String output) {
        return Pattern.compile("SHA-256 [0-9a-f]{64}")
                .matcher(output)
                .results()
                .map(MatchResult::group)
                .toList();
    }

    @Override
    protected void prepare(int build) throws IOException {
        staged();
        mock().answerUploads(MockAnswer.cutAfterTheRequest());
    }

    @Override
    protected void check(int build) throws IOException {
        String text = Examples.example("staged-release.yml");

        String files = stagedJob(text, "reviewed", "1.1.0", true);
        String lost = job(Platform.GITHUB_ACTIONS, text, "reviewed", files, false);
        sent("my-api", "1.1.0", "public/my-api.json");

        files = stagedJob(text, "reviewed", "1.1.0", true);
        String again = job(Platform.GITHUB_ACTIONS, text, "reviewed", files, true);
        sentStaged("public");

        tokenRequests(4);
        expect(checksums(lost).size() == 3, "not three checksums");
        expect(checksums(lost).equals(checksums(again)), "other checksums");
    }
}
