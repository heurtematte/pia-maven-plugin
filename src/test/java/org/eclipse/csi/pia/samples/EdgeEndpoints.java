package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Addresses that are unusual or wrong, and the order of a POM and the environment variables. */
public final class EdgeEndpoints extends Sample {
    @Override
    protected String path(int build) {
        return build == 1 ? "" : super.path(build);
    }

    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        switch (build) {
            case 1 -> sent("my-product", "1.1.0", "target/bom.json");
            case 2 ->
                says(
                        "The plugin found 1 problem",
                        "Option endpoint (environment variable PIA_ENDPOINT): ",
                        "Set the base address of the installation, such as https://pia.example.org.");
            case 3 -> {
                says("The plugin found 1 problem", "Option endpoint (environment variable PIA_ENDPOINT): ");
                nowhere("invented-password");
            }
            case 4 -> {
                sent("my-product", "1.1.0", "target/bom.json");
                matches("Address: .*/edge-endpoints \\(POM org\\.example:my-product, line \\d+\\)");
                matches("Audience: \"pia\\.example\\.org\" \\(POM org\\.example:my-product, line \\d+\\)");
            }
            default -> {
                says("The plugin found 2 problems", "Option endpoint (POM ", "Option audience (POM ");
                says(
                        "The plugin does not use the environment variable instead.",
                        "The plugin does not use the environment variable or the host of the address instead.");
            }
        }
    }
}
