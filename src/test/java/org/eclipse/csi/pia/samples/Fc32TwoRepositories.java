package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** FC-32: two repositories publish a module with the same name and version. PIA accepts both, so the plugin shows the groupId behind the name. */
public final class Fc32TwoRepositories extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("first/api/target/bom.json", "api", "1.0.0");
        sbom("second/api/target/bom.json", "api", "1.0.0");
    }

    @Override
    protected void check(int build) throws IOException {
        String repository = build == 1 ? "first" : "second";
        sent("api", "1.0.0", repository + "/api/target/bom.json");
        saysInOrder("Product \"api\" (artifactId of org.example." + repository + ":api)", "Sending SBOM 1 of 1");
    }
}
