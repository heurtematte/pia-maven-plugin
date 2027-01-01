package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;
import org.eclipse.csi.pia.project.Examples;
import org.eclipse.csi.pia.project.Examples.Platform;

/** SEC-001d: the repository with the parent POM still offers the SBOMs of an attempt that was given up. Two wrong versions copy these: build 2 uses the settings for this repository, and build 3 calls Maven in the checkout, with a mirror only for Maven Central itself. */
public final class Sec001dAbandonedAttempt extends StagedSample {
    @Override
    protected void prepare(int build) throws IOException {
        staged();
        String pom = Files.readString(folder().resolve("reviewed/pom.xml"));
        String parent = "<parent><groupId>org.example</groupId><artifactId>company-parent</artifactId>"
                + "<version>1</version><relativePath/></parent>";
        pom = replace(pom, "</modelVersion>", "</modelVersion>" + parent);
        write(
                "reviewed/pom.xml",
                replace(
                        pom,
                        "</project>",
                        SetupRepositories.repositories("company", other().getParent()) + "</project>"));
        write("reviewed/.mvn/publish-settings.xml", settingsExample("company/publish-settings.xml"));
        write("reviewed/.mvn/groupId-company.txt", Examples.example("company/groupId-company.txt"));
        if (build == 3) {
            String settings = settingsExample("staged-settings.xml");
            write("reviewed/.mvn/staged-settings.xml", replace(settings, "<mirrorOf>*<", "<mirrorOf>central<"));
        }
    }

    @Override
    protected void check(int build) throws IOException {
        String text = withFilter(Examples.example("staged-release.yml"), "company");
        String first = switch (build) {
            case 1 -> text;
            case 2 ->
                replace(text, "$GITHUB_WORKSPACE/.mvn/staged-settings", "$GITHUB_WORKSPACE/.mvn/publish-settings");
            default ->
                replace(text, "copy_sbom() {", "copy_sbom() (\n            cd \"$GITHUB_WORKSPACE\"")
                        .replace("$2/target\"", "$RUNNER_TEMP/released/$2/target\"")
                        .replace("mv \"$2/target", "mv \"$RUNNER_TEMP/released/$2/target")
                        .replace(
                                "\"$2/target/bom.json\"\n          }",
                                "\"$RUNNER_TEMP/released/$2/target/bom.json\"\n          )");
        };

        String files = stagedJob(first, "reviewed", "1.1.0", true);
        job(Platform.GITHUB_ACTIONS, text, "reviewed", files, true);

        sentStaged(build == 1 ? "public" : "abandoned");
        tokenRequests(3);
    }
}
