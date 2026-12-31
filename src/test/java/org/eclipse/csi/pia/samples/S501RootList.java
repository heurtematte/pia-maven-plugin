package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

/** Story 5, scenario 1: the root project selects only the SBOM of the whole product, which the CycloneDX Maven plugin creates. */
public final class S501RootList extends Sample {
    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.1.0", "target/bom.json");
        saysInOrder("Building engine 1.1.0", "Publishing 1 SBOM to PIA");
        saysTimes(2, "This project selects no SBOM itself.");
        for (String module : List.of("api", "engine")) {
            expect(Files.exists(folder().resolve(module + "/target/bom.json")), module + " has no SBOM");
            nowhere("\"" + module + "/target/bom.json\"");
        }
    }
}
