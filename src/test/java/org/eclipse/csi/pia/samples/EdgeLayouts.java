package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

/** An aggregator in a folder next to its modules, one inside another one, and a checkout in the build folder of another project. */
public final class EdgeLayouts extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("api/target/bom.json", "api", "1.1.0");
        sbom("engine/target/bom.json", "engine", "1.1.0");
        sbom("nested/group/tck/target/bom.json", "tck", "1.1.0");
        String checkout = "outer/target/checkout/";
        sbom(checkout + "group/tck/target/bom.json", "tck", "1.1.0");
        for (String pom : List.of("pom.xml", "group/pom.xml", "group/tck/pom.xml")) {
            String content = Files.readString(folder().resolve("nested").resolve(pom));
            write(
                    checkout + pom,
                    content.replace(
                            "<artifactId>my-product</artifactId>",
                            "<artifactId>my-product</artifactId><relativePath>../../../pom.xml</relativePath>"));
        }
    }

    @Override
    protected void check(int build) throws IOException {
        switch (build) {
            case 1 -> {
                sent("api", "1.1.0", "api/target/bom.json");
                sent("engine", "1.1.0", "engine/target/bom.json");
                says("1. \"../api/target/bom.json\"");
            }
            case 2 -> {
                problems(1);
                says("does not count, because this build leaves out org.example:aggregator.");
            }
            case 3 -> sent("tck", "1.1.0", "nested/group/tck/target/bom.json");
            case 4 -> {
                problems(1);
                says("does not count, because org.example:group is a module of another project (\"../pom.xml\").");
            }
            default -> sent("tck", "1.1.0", "outer/target/checkout/group/tck/target/bom.json");
        }
    }
}
