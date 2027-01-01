package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** The name of a file contains a command of a CI platform and a line break. */
public final class EdgeHostileFileName extends Sample {
    private static final String FILE = "target/bom\n::error::Injected\n##[error]Injected\u001b[31m.json";

    @Override
    protected void prepare(int build) throws IOException {
        sbom(FILE, "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.1.0", FILE);
        saysNot("::", "\nInjected");
        says("Publishing 1 SBOM to PIA");
    }
}
