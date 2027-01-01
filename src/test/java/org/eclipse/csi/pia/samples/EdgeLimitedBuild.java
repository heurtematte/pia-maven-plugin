package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** A build with only a part of the modules names the others, because an SBOM of the whole product may lack them. A direct call takes the SBOMs of another build. */
public final class EdgeLimitedBuild extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("engine/target/bom.json", "engine", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        String notCounting =
                "The list of the root project does not count, because this build leaves out org.example:my-product.";
        if (build != 4) {
            sent("my-product", "1.1.0", "target/bom.json");
            saysNot(notCounting);
        }
        if (build == 4 || build == 5) {
            sent("engine", "1.1.0", "engine/target/bom.json");
        }
        switch (build) {
            case 1 -> leftOut("org.example:api, org.example:engine");
            case 2 -> leftOut("org.example:engine");
            case 3 -> leftOut("\"api\", \"engine\"");
            case 4 -> {
                leftOut("org.example:api");
                says(notCounting);
            }
            default -> saysNot("This build leaves out modules");
        }
    }

    private void leftOut(String modules) {
        says("[WARNING] This build leaves out modules: " + modules
                + ". An SBOM of the whole product may be incomplete.");
    }
}
