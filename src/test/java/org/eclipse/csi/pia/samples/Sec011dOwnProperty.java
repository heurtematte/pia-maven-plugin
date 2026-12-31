package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;

/** SEC-011d: the parent POM sets the product name and the version as elements, and Maven prefers them to a property. The property in the own POM still counts, in build 2 also for the version. */
public final class Sec011dOwnProperty extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        if (build == 2) {
            String pom = Files.readString(folder().resolve("pom.xml"));
            write("pom.xml", pom.replace("</sample>", "</sample><pia.productVersion>1.1.0-GA</pia.productVersion>"));
        }
    }

    @Override
    protected void check(int build) throws IOException {
        sent("Own Name", build == 1 ? "1.1.0" : "1.1.0-GA", "target/bom.json");
        saysNot("The product name from ");
        saysTimes(build == 1 ? 1 : 0, "The product version from ");
    }
}
