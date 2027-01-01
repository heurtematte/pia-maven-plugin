package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;

/** SEC-011a: the Flatten Maven Plugin replaces the POM during the build. The project names its product in its own POM, in build 1 as an element and in build 2 as a property. In build 3, it names none, and the name of its parent POM is ignored. */
public final class Sec011aFlatten extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        String pom = Files.readString(folder().resolve("pom.xml"))
                .replace("<productName>Own Name</productName>", "")
                .replace("<pia.productName>Own Name</pia.productName>", "");
        if (build == 1) {
            pom = pom.replace("<enabled>", "<productName>Own Name</productName><enabled>");
        } else if (build == 2) {
            pom = pom.replace("<revision>", "<pia.productName>Own Name</pia.productName><revision>");
        }
        write("pom.xml", pom);
    }

    @Override
    protected void check(int build) throws IOException {
        says("Generating flattened POM of project org.example:my-product:pom:1.1.0");
        expect(Files.exists(folder().resolve("target/.flattened-pom.xml")), "the POM was not replaced");
        sent(build == 3 ? "my-product" : "Own Name", "1.1.0", "target/bom.json");
    }
}
