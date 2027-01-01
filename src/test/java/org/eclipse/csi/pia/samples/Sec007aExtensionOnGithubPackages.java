package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;
import org.eclipse.csi.pia.project.Examples;
import org.eclipse.csi.pia.project.Examples.Platform;

/**
 * SEC-007a: GitHub Packages offers an extension that otherwise only the repository of the project has. With the group
 * filter, Maven does not ask GitHub Packages for it, and the job stops. In build 2, the filter allows its group, and the
 * extension runs. In build 3, the complete settings of the example also have the list of checksums. The first two builds
 * leave this list out, because it would hide the effect of the filter.
 */
public final class Sec007aExtensionOnGithubPackages extends JobSample {
    @Override
    protected void prepare(int build) throws IOException {
        example("project-pom.xml", "reviewed/pom.xml");
        String pom = Files.readString(folder().resolve("reviewed/pom.xml"));
        String extension = "<extensions><extension><groupId>org.example</groupId><artifactId>own-extension</artifactId>"
                + "<version>1</version></extension></extensions>";
        write("reviewed/pom.xml", replace(pom, "<plugins>", extension + "<plugins>"));
        String settings = settingsExample("github-packages/publish-settings.xml");
        String checksums = "<aether.artifactResolver.postProcessor.trustedChecksums>";
        write(
                "reviewed/.mvn/publish-settings.xml",
                build == 3 ? settings : replace(settings, checksums + "true", checksums + "false"));
        write("reviewed/.mvn/checksums.sha1", "");
        String filter = Examples.example("github-packages/groupId-github.txt");
        write("reviewed/.mvn/groupId-github.txt", build == 2 ? filter + "org.example\n" : filter);
        sbom("files/target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        String text = withFilter(Platform.OTHER.example(), "github");
        String output = job(Platform.OTHER, text, "reviewed", "files", build == 2);

        expect(output.contains(TRACE + ": an extension") == (build == 2), "the extension of GitHub Packages");
        if (build == 1) {
            says("org.example:own-extension:jar:1");
        }
        if (build == 2) {
            sent("my-product", "1.1.0", "files/target/bom.json");
        } else {
            begun(0);
        }
    }
}
