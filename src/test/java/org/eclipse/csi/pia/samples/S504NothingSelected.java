package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 5, scenario 4: a project with several modules selects nothing, or its pattern finds nothing. */
public final class S504NothingSelected extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("api/target/bom.json", "api", "1.1.0");
        sbom("engine/target/bom.json", "engine", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        problems(1);
        if (build == 1) {
            saysTimes(3, "This project selects no SBOM itself.");
            says(
                    "Option sboms: no project of this build selects an SBOM. A project with several modules has no"
                            + " default.",
                    "Write <sboms><sbom><file>target/bom.json</file></sbom></sboms> into the configuration");
        } else {
            matches(
                    "Option file \\(POM org.example:my-product, line \\d+\\): the pattern \"\\*/target/sbom.json\" finds"
                            + " no file in the folder ");
            says("Create the SBOMs before the publication, or select others with <file>");
        }
    }
}
