package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** FC-18: the files of the build job were unpacked in the wrong place, below the build folder of the root project. */
public final class Fc18WrongPlace extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/api/target/bom.json", "api", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        problems(1);
        matches("\"target/api/target/bom.json\" \\(POM org.example:my-product, line \\d+\\): the SBOM states the name"
                + " \"api\", but the project has the artifactId \"my-product\"\\.");
    }
}
