package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;
import org.eclipse.csi.pia.project.Examples;
import org.eclipse.csi.pia.project.Examples.Platform;

/**
 * FC-25, and 001, Story 1, scenario 6: the build job also hands over a changed POM. Only the SBOMs reach the checkout.
 * Builds 1 to 4 are the job of each platform, with the POM of the project for one SBOM, which the CycloneDX Maven plugin
 * has written in build 1, and with the dedicated POM for several modules. Build 5 takes over all files.
 */
public final class Fc25FilesOfTheBuildJob extends JobSample {
    @Override
    protected void prepare(int build) throws IOException {
        example("project-pom.xml", "pom.xml");
        example("project-pom.xml", "reviewed/pom.xml");
        settings("reviewed", central().toUri().toString());
        example("publish/pom.xml", "reviewed/publish/pom.xml");
        settings("reviewed/publish", central().toUri().toString());
        example("project-pom.xml", "files/pom.xml");
        String pom = Files.readString(folder().resolve("files/pom.xml"));
        write("files/pom.xml", replace(pom, "<endpoint>", "<productName>foreign</productName><endpoint>"));
        sbom("files/core/target/bom.json", "my-core", "1.1.0");
        sbom("files/api/target/bom.json", "my-api", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        write("files/target/bom.json", Files.readString(folder().resolve("target/bom.json")));
        Platform platform = Platform.values()[(build - 1) % 4];
        String text = platform.example();
        if (build == 5) {
            job(platform, replace(text, COPY, COPY_EVERYTHING), "reviewed", "files", true);
            tokenRequests(1);
            sent("foreign", "1.1.0", "files/target/bom.json");
            return;
        }

        job(platform, text, "reviewed", "files", true);
        sent("my-product", "1.1.0", "files/target/bom.json");

        job(platform, Examples.withDedicatedPom(platform), "reviewed", "files", true);
        sent("my-core", "1.1.0", "files/core/target/bom.json");
        sent("my-api", "1.1.0", "files/api/target/bom.json");
        tokenRequests(platform == Platform.GITHUB_ACTIONS ? 3 : 0);
    }
}
