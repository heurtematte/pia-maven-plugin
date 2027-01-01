package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;
import org.eclipse.csi.pia.project.Examples;
import org.eclipse.csi.pia.project.Examples.Platform;

/**
 * SEC-021a: with the dedicated POM, the version comes from the tag v1.1.0. In build 1, one of two SBOMs states another
 * version, and nothing is sent. In build 2, the only one does, and the plugin shows both versions. In build 3, both SBOMs
 * state the version of the tag.
 */
public final class Sec021aOtherVersionThanTheTag extends JobSample {
    @Override
    protected void prepare(int build) throws IOException {
        example("publish/pom.xml", "reviewed/publish/pom.xml");
        settings("reviewed/publish", central().toUri().toString());
        if (build == 2) {
            String pom = Files.readString(folder().resolve("reviewed/publish/pom.xml"));
            int second = pom.indexOf("<sbom>", pom.indexOf("</sbom>"));
            write("reviewed/publish/pom.xml", pom.substring(0, second) + pom.substring(pom.indexOf("</sboms>")));
        }
        sbom("files/core/target/bom.json", "my-core", build == 2 ? "1.2.0" : "1.1.0");
        sbom("files/api/target/bom.json", "my-api", build == 1 ? "1.2.0" : "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        job(Platform.OTHER, Examples.withDedicatedPom(Platform.OTHER), "reviewed", "files", build != 1);

        if (build == 1) {
            problems(1);
            says("\"1.1.0\"", "\"1.2.0\"");
            return;
        }
        sent("my-core", "1.1.0", "files/core/target/bom.json");
        if (build == 2) {
            matches("^\\[WARNING\\] .*\"1.2.0\"");
        } else {
            sent("my-api", "1.1.0", "files/api/target/bom.json");
            saysNot("\"1.2.0\"");
        }
    }
}
