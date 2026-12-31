package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.util.List;

/** Story 3, scenario 6: each on/off option accepts only true and false, and one message names all mistakes. */
public final class S306WrongValues extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) {
        saysTimes(1, "No SBOM was sent.");
        if (build == 1) {
            says("The plugin found 7 problems before it obtained a token:");
            wrong("enabled", "yes");
            wrong("skip", "1");
            wrong("skipSnapshots", "TRUE");
            wrong("dryRun", "on");
            wrong("latest", "no");
            wrong("allowHttpOnLoopback", "maybe");
            wrong("latest", "0");
            saysTimes(7, "Use true or false.");
            return;
        }
        says("The plugin found 6 problems before it obtained a token:");
        for (String option : List.of("enabled", "skip", "skipSnapshots", "dryRun", "latest", "allowHttpOnLoopback")) {
            matches("Option " + option + " \\(POM org.example:my-product, line \\d+\\): it uses a property that has no"
                    + " value\\.");
        }
        saysTimes(6, "Use true or false.");
    }

    private void wrong(String option, String value) {
        matches("Option " + option + " \\(POM org.example:my-product, line \\d+\\): the value \"" + value
                + "\" is not valid\\.");
    }
}
