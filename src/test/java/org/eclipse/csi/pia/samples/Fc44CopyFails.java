package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;
import org.eclipse.csi.pia.project.Examples;
import org.eclipse.csi.pia.project.Examples.Platform;

/** FC-44: the SBOMs of two modules have been copied from the repository, and that of the third one is missing there. The first job stops, so the platform does not start the second one. The wrong version in build 2 goes on. */
public final class Fc44CopyFails extends StagedSample {
    @Override
    protected void prepare(int build) throws IOException {
        staged();
    }

    @Override
    protected void check(int build) throws IOException {
        String text = Examples.example("staged-release.yml");
        if (build == 1) {
            String files = stagedJob(text, "reviewed", "1.2.0", false);
            says("my-api:json:cyclonedx:1.2.0");
            expect(Files.exists(folder().resolve(files + "/core/target/bom.json")), "the second copy is missing");
            return;
        }
        String files = stagedJob(
                replace(text, "copy_sbom my-api api", "copy_sbom my-api api || true"), "reviewed", "1.2.0", true);
        job(Platform.GITHUB_ACTIONS, text, "reviewed", files, false);
        problems(2);
        tokenRequests(0);
    }
}
