package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

/** SEC-015a: with a library that contains no class, the first look into an SBOM ends with an unforeseen error. */
public final class Sec015aEmptyLibrary extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        new JarOutputStream(Files.newOutputStream(folder().resolve("empty.jar")), new Manifest()).close();
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) {
        if (build == 1) {
            says("BUILD SUCCESS");
            return;
        }
        says(
                "Step \"check the configuration and the SBOMs\" failed because of an unexpected error.",
                "No SBOM was sent, and no token was obtained.",
                "Error: java.lang.NoClassDefFoundError at org.eclipse.csi.pia.",
                "Report this error",
                "BUILD FAILURE",
                "Total time");
        nowhere("tools/jackson/core/JsonFactory");
    }
}
