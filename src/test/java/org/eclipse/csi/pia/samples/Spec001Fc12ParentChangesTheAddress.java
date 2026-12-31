package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;

/** 001-FC-12: only the version of the parent POM is new, and it changes the address of PIA. */
public final class Spec001Fc12ParentChangesTheAddress extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        if (build == 2) {
            String parent = Files.readString(folder().resolve("pom.xml"));
            write("pom.xml", parent.replace("<version>1<", "<version>2<").replace("//127.0.0.1:", "//localhost:"));
        }
        sbom("old/target/bom.json", "my-product", "1.1.0");
        sbom("new/target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        if (build <= 2) {
            says("Installing ", "company-of-001-fc-12-" + build + ".pom");
            return;
        }
        sent("my-product", "1.1.0", (build == 3 ? "old" : "new") + "/target/bom.json");
        String host = build == 3 ? "127\\.0\\.0\\.1" : "localhost";
        matches("^\\[INFO\\]   Address:  http://" + host
                + ":\\d+/\\S+ \\(POM org\\.example:company-of-001-fc-12, line \\d+\\)$");
        saysInOrder("  Address:  http://", "Sending SBOM 1 of 1");
    }
}
