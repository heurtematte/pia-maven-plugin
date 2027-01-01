package org.eclipse.csi.pia.samples;

import java.io.IOException;
import org.eclipse.csi.pia.project.Examples.Platform;

/**
 * SEC-002a: the files of the build job contain a {@code .mvn} folder, and that of the project contains only the settings
 * of the job. Maven loads nothing of the build. Builds 1 to 4 are the job of each platform. Build 5 takes over all files,
 * and each of the three files then leaves a trace.
 */
public final class Sec002aMvnFolderOfTheBuild extends JobSample {
    @Override
    protected void prepare(int build) throws IOException {
        example("project-pom.xml", "reviewed/pom.xml");
        settings("reviewed", central().toUri().toString());
        write("files/.mvn/extensions.xml", EXTENSIONS);
        write("files/.mvn/jvm.config", "-showversion\n");
        write("files/.mvn/maven.config", "--show-version\n");
        sbom("files/target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        Platform platform = Platform.values()[(build - 1) % 4];
        String text = platform.example();

        String output =
                job(platform, build == 5 ? replace(text, COPY, COPY_EVERYTHING) : text, "reviewed", "files", true);

        for (String trace : new String[] {TRACE + ": an extension", "Runtime Environment", "Maven home: "}) {
            expect(output.contains(trace) == (build == 5), "the trace \"" + trace + "\"");
        }
        tokenRequests(platform == Platform.GITHUB_ACTIONS ? 1 : 0);
        sent("my-product", "1.1.0", "files/target/bom.json");
    }
}
