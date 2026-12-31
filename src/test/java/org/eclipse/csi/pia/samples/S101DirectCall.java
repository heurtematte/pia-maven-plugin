package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Story 1, scenario 1: a separate job publishes the SBOM of an earlier one, with the documented POM. */
public final class S101DirectCall extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        example("project-pom.xml", "pom.xml");
        property("pia.allowHttpOnLoopback", "true");
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.1.0", "target/bom.json");
        saysInOrder(
                "Publishing 1 SBOM to PIA",
                "Sending SBOM 1 of 1: \"my-product\" \"1.1.0\"",
                "Accepted by PIA: \"my-product\" \"1.1.0\"",
                "It is not processed yet.",
                "Address for following the processing: \"http://127.0.0.1:",
                "(not contacted)",
                "BUILD SUCCESS");
        saysNot(":compile (", ":testCompile (", ":test (", "cyclonedx-maven-plugin");
    }
}
