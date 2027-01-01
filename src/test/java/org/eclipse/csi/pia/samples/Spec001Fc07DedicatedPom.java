package org.eclipse.csi.pia.samples;

import java.io.IOException;
import org.eclipse.csi.pia.project.Examples;
import org.eclipse.csi.pia.project.Examples.Platform;

/**
 * 001-FC-07: the repository has an extension that would leave a trace. With the dedicated POM, it does not run. Builds 1
 * to 4 are the job of each platform. Build 5 starts Maven in the folder above. The script of Maven looks for the folder
 * {@code .mvn} next to the POM only if a space follows {@code --file}, not an equals sign.
 */
public final class Spec001Fc07DedicatedPom extends JobSample {
    @Override
    protected void prepare(int build) throws IOException {
        write("reviewed/.mvn/extensions.xml", EXTENSIONS);
        settings("reviewed", central().toUri().toString());
        example("publish/pom.xml", "reviewed/publish/pom.xml");
        settings("reviewed/publish", central().toUri().toString());
        sbom("files/core/target/bom.json", "my-core", "1.1.0");
        sbom("files/api/target/bom.json", "my-api", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        Platform platform = Platform.values()[(build - 1) % 4];
        String text = Examples.withDedicatedPom(platform);
        if (build == 5) {
            text = replace(
                    replace(text, "cd publish\n", "cd .\n"),
                    "mvn --batch-mode",
                    "mvn --file=publish/pom.xml --batch-mode");
        }

        String output = job(platform, text, "reviewed", "files", true);

        expect(output.contains(TRACE) == (build == 5), "the extension of the repository");
        tokenRequests(platform == Platform.GITHUB_ACTIONS ? 2 : 0);
        sent("my-core", "1.1.0", "files/core/target/bom.json");
        sent("my-api", "1.1.0", "files/api/target/bom.json");
    }
}
