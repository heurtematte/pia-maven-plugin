package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;

/**
 * 001, Story 2, scenario 6: after the publication, an extension looks for the token in the properties and the session.
 * The base class looks for it in all files, here also in the folder for temporary ones. The last build leaves a token
 * behind on purpose, which shows that the extension finds one.
 */
public final class Spec001S206NothingLeftBehind extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        Files.createDirectories(folder().resolve("temporary"));
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        if (build == 1) {
            says("BUILD SUCCESS");
            return;
        }
        tokenRequests(1);
        sent("my-product", "1.1.0", "target/bom.json");
        saysInOrder("Accepted by PIA", "Token finder: ", " of many texts");
        if (output().contains("Token finder: 0 of") != (build == 2)) {
            problem(build == 2 ? "the token is still there" : "the extension finds nothing");
        }
    }
}
