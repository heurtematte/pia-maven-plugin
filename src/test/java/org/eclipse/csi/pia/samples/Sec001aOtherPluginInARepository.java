package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;
import org.eclipse.csi.pia.project.Examples.Platform;

/**
 * SEC-001a: a parent POM on Maven Central names a repository that offers another plugin under the same coordinates, in
 * build 2 under the ID "central". The settings of the job lead Maven to Maven Central for every repository. In build 3,
 * they do so only for Maven Central itself.
 */
public final class Sec001aOtherPluginInARepository extends JobSample {
    @Override
    protected void prepare(int build) throws IOException {
        example("project-pom.xml", "reviewed/pom.xml");
        String pom = Files.readString(folder().resolve("reviewed/pom.xml"));
        String parent = "<parent><groupId>org.example</groupId><artifactId>parent-with-"
                + (build == 2 ? "central" : "other") + "</artifactId><version>1</version><relativePath/></parent>";
        write("reviewed/pom.xml", replace(pom, "</modelVersion>", "</modelVersion>" + parent));
        String settings = settingsText(central().toUri().toString());
        write(
                "reviewed/.mvn/publish-settings.xml",
                build == 3 ? replace(settings, "<mirrorOf>*<", "<mirrorOf>central<") : settings);
        sbom("files/target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        String output = job(Platform.OTHER, Platform.OTHER.example(), "reviewed", "files", true);

        expect(output.contains(TRACE + ": another plugin") == (build == 3), "the plugin of the other repository");
        if (build != 3) {
            sent("my-product", "1.1.0", "files/target/bom.json");
        }
    }
}
