package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;

/** SEC-011f: an active profile of settings.xml and the own POM set the property pia.productName. Maven then hides the value of the POM. In build 2, an element in the own POM avoids this. */
public final class Sec011fSettingsAndOwnPom extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        if (build == 2) {
            String pom = Files.readString(folder().resolve("pom.xml"));
            write("pom.xml", pom.replace("<audience>", "<productName>Element</productName><audience>"));
        }
    }

    @Override
    protected void check(int build) throws IOException {
        if (build == 1) {
            problems(1);
            matches("Option productName \\(.*of-the-user.*\\): this profile hides the value that a POM sets");
        } else {
            sent("Element", "1.1.0", "target/bom.json");
        }
    }
}
