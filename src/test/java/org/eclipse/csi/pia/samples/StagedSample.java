package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

/** The base of the samples about a staged release, with the project from {@code docs/examples/staged-release.yml}. */
abstract class StagedSample extends JobSample {
    /** Writes the checkout of the tag, and the SBOMs of both attempts to compare with what PIA receives. */
    protected final void staged() throws IOException {
        example("project-pom.xml", "reviewed/pom.xml");
        String pom = Files.readString(folder().resolve("reviewed/pom.xml"));
        pom = replace(pom, "</audience>", "</audience><sboms><sbom><file>**/target/bom.json</file></sbom></sboms>");
        pom = replace(
                pom,
                "  <build>",
                "  <packaging>pom</packaging><modules><module>core</module><module>api</module></modules><build>");
        write("reviewed/pom.xml", pom);
        for (String module : List.of("core", "api")) {
            write(
                    "reviewed/" + module + "/pom.xml",
                    "<project><modelVersion>4.0.0</modelVersion><parent><groupId>org.example</groupId>"
                            + "<artifactId>my-product</artifactId><version>1.1.0</version></parent>"
                            + "<artifactId>my-" + module + "</artifactId><packaging>pom</packaging></project>");
        }
        settings("reviewed", central().toUri().toString());
        write("reviewed/.mvn/staged-settings.xml", settingsExample("staged-settings.xml"));
        for (String name : SetupParent.STAGED) {
            write("public/" + name + ".json", SetupParent.released(name, "1.1.0"));
            write("abandoned/" + name + ".json", SetupParent.abandoned(name));
        }
    }

    /** PIA has received the three SBOMs of this attempt, in the order of their paths. */
    protected final void sentStaged(String attempt) throws IOException {
        for (String name : List.of("my-api", "my-core", "my-product")) {
            sent(name, "1.1.0", attempt + "/" + name + ".json");
        }
    }
}
