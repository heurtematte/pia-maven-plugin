package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.util.List;

/** Parts of maven-goal.md, "Rules for all options", that no other sample shows: rules 2 to 5 and 8. */
public final class EdgeOptionRules extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        for (String module : List.of("empty", "empty-with-parent", "element-and-property", "not-enabled")) {
            sbom(module + "/target/bom.json", module, "1.1.0");
        }
    }

    @Override
    protected void check(int build) {
        switch (build) {
            case 1 -> {
                problems(1);
                matches("Option endpoint \\(POM org.example:empty, line \\d+\\): it is set but empty\\.");
                says("The plugin does not use the environment variable instead.");
            }
            case 2 -> says("The publication of SBOMs is not enabled for this project.", "BUILD SUCCESS");
            case 3 -> {
                problems(1);
                says("Option tokenSource (command line): it is set but empty.");
            }
            case 4 ->
                // The parent POM sets the opposite inside an execution, and Maven itself would prefer that.
                saysInOrder(
                        "The publication of SBOMs is skipped: the option skip is on (POM org.example:skips-itself, line ",
                        "The publication of SBOMs is not enabled for this project.",
                        "BUILD SUCCESS");
            default -> {
                problems(2);
                matches("Option latest \\(POM org.example:not-enabled, line \\d+\\)");
                matches("Option productName \\(POM org.example:not-enabled, line \\d+\\)");
            }
        }
    }
}
