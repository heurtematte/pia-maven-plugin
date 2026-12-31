package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** FC-36: a second build of the same version has produced another SBOM. Only the checksum shows it. */
public final class Fc36OtherFileSameVersion extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0", build == 1 ? "1.6" : "1.5");
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.1.0", "target/bom.json");
        says("SHA-256 " + checksum() + ",");
        if (build == 1) {
            write("first-run.txt", checksum());
        } else {
            saysNot(Files.readString(folder().resolve("first-run.txt")));
        }
    }

    private String checksum() throws IOException {
        try {
            byte[] content = Files.readAllBytes(folder().resolve("target/bom.json"));
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
