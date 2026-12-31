package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** A pattern does not follow a link to a folder. Two paths that lead to one file are a mistake. */
public final class EdgeLinks extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("api/target/bom.json", "api", "1.1.0");
        sbom("engine/target/bom.json", "engine", "1.1.0");
        if (build == 1) {
            Files.createSymbolicLink(folder().resolve("current"), folder().resolve("api"));
            Files.createSymbolicLink(folder().resolve("api/target/other-name.json"), Path.of("bom.json"));
        }
    }

    @Override
    protected void check(int build) throws IOException {
        if (build == 1) {
            sent("api", "1.1.0", "api/target/bom.json");
            sent("engine", "1.1.0", "engine/target/bom.json");
            return;
        }
        problems(1);
        says("\"api/target/bom.json\" and \"api/target/other-name.json\"", "this is the same file");
    }
}
