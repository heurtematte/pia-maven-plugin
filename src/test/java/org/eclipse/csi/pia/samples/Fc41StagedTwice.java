package org.eclipse.csi.pia.samples;

import java.io.IOException;
import org.eclipse.csi.pia.project.Examples;
import org.eclipse.csi.pia.project.Examples.Platform;

/** FC-41, and Story 7, scenario 10: the commands of docs/examples/staged-release.yml. The user repository of the agent still holds the SBOMs of the attempt that was given up. Build 2 runs the workflow again. The wrong version in build 3 uses the user repository. */
public final class Fc41StagedTwice extends StagedSample {
    @Override
    protected void prepare(int build) throws IOException {
        staged();
        for (String name : SetupParent.STAGED) {
            write("user-repository/" + SetupParent.staged(name, "1.1.0"), SetupParent.abandoned(name));
        }
    }

    @Override
    protected void check(int build) throws IOException {
        String text = Examples.example("staged-release.yml");
        String first = build == 3
                ? replace(
                        text,
                        "$RUNNER_TEMP/repository",
                        folder().resolve("user-repository").toString())
                : text;

        String files = stagedJob(first, "reviewed", "1.1.0", true);
        job(Platform.GITHUB_ACTIONS, text, "reviewed", files, true);

        sentStaged(build == 3 ? "abandoned" : "public");
        tokenRequests(3);
    }
}
