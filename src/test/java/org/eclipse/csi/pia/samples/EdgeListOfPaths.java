package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;

/** Several files in one project, in their order. One lies outside of its folder, and one is selected twice. */
public final class EdgeListOfPaths extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        write("product/pom.xml", Files.readString(folder().resolve("pom.xml")));
        sbom("product/sbom/first.json", "first", "1.1.0");
        sbom("product/sbom/second.json", "second", "1.1.0");
        sbom("elsewhere/third.json", "third", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        if (build == 1) {
            sent("second", "1.1.0", "product/sbom/second.json");
            sent("first", "1.1.0", "product/sbom/first.json");
            sent("third", "1.1.0", "elsewhere/third.json");
            says("1. \"sbom/second.json\"", "2. \"sbom/first.json\"", "3. \"../elsewhere/third.json\"");
        } else {
            says("\"sbom/first.json\" and \"sbom/first.json\"", "this is the same file", "Select each file only once.");
        }
    }
}
