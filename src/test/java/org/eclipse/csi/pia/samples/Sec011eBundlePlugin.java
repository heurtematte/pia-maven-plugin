package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;

/** SEC-011e: the Maven Bundle Plugin gives a skipped module a POM file in another folder during the build. */
public final class Sec011eBundlePlugin extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("api/target/bom.json", "api", "1.1.0");
        sbom("engine/target/bom.json", "engine", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        sent("engine", "1.1.0", "engine/target/bom.json");
        expect(
                Files.exists(folder().resolve("api/target/dependency-reduced-pom.xml")),
                "the Bundle Plugin has written no POM");
        matches("Left out \\(skip, POM org.example:api, line \\d+\\): \"api/target/bom.json\"$");
    }
}
