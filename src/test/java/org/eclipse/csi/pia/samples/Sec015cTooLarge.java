package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;

/** SEC-015c: an SBOM that does not fit into the memory of Maven. */
public final class Sec015cTooLarge extends Sample {
    private static final long SIZE = 300L * 1024 * 1024;

    @Override
    protected void prepare(int build) throws IOException {
        sbom("sbom/small.json", "small", "1.1.0");
        try (RandomAccessFile file =
                new RandomAccessFile(folder().resolve("sbom/large.json").toFile(), "rw")) {
            file.setLength(SIZE);
        }
    }

    @Override
    protected void check(int build) throws IOException {
        Files.delete(folder().resolve("sbom/large.json")); // The search for secrets would read all of it.
        says(
                "The plugin was reading or checking \"sbom/large.json\" (" + SIZE + " bytes).",
                "No SBOM was sent, and no token was obtained.",
                "MAVEN_OPTS=-Xmx2g",
                "BUILD FAILURE",
                "Total time");
        saysNot("Report this error", "Sending SBOM");
    }
}
