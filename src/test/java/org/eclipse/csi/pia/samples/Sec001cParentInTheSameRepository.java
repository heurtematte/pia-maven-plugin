package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;
import org.eclipse.csi.pia.project.Examples;
import org.eclipse.csi.pia.project.Examples.Platform;

/** SEC-001c: the parent POM lies in a repository that also offers another plugin under the same coordinates. Builds 1 to 4 are the job of each platform with the files in docs/examples/company/. It finds the parent POM and runs the right plugin. Without the filter file, it stops before it calls Maven. Build 5 is the documented test with an empty file, which has to fail. The wrong version in build 6 neither has the file nor prints it. */
public final class Sec001cParentInTheSameRepository extends JobSample {
    @Override
    protected void prepare(int build) throws IOException {
        example("project-pom.xml", "reviewed/pom.xml");
        String pom = Files.readString(folder().resolve("reviewed/pom.xml"));
        String parent = "<parent><groupId>org.example</groupId><artifactId>company-parent</artifactId>"
                + "<version>1</version><relativePath/></parent>";
        write("reviewed/pom.xml", replace(pom, "</modelVersion>", "</modelVersion>" + parent));
        write("reviewed/.mvn/publish-settings.xml", settingsExample("company/publish-settings.xml"));
        Files.deleteIfExists(folder().resolve("reviewed/.mvn/groupId-company.txt"));
        sbom("files/target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        Platform platform = Platform.values()[Math.min(build, 4) - 1];
        String text = withFilter(platform.example(), "company");
        String filter = "reviewed/.mvn/groupId-company.txt";
        switch (build) {
            case 5 -> {
                write(filter, "");
                String output = job(platform, text, "reviewed", "files", false);
                expect(!output.contains(TRACE), "foreign code ran");
                says("Non-resolvable parent POM", "org.example:company-parent");
            }
            case 6 -> {
                String output = job(platform, platform.example(), "reviewed", "files", true);
                expect(output.contains(TRACE + ": another plugin"), "the filter was not necessary");
            }
            default -> {
                String stopped = job(platform, text, "reviewed", "files", false);
                expect(stopped.contains("groupId-company.txt"), "the reason is missing");
                expect(!stopped.contains("Scanning for projects"), "the job has called Maven");

                write(filter, Examples.example("company/groupId-company.txt"));
                String output = job(platform, text, "reviewed", "files", true);
                expect(!output.contains(TRACE), "foreign code ran");
                sent("my-product", "1.1.0", "files/target/bom.json");
                tokenRequests(platform == Platform.GITHUB_ACTIONS ? 1 : 0);
            }
        }
    }
}
