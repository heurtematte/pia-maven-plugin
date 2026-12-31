package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** FC-10: the property behind the skip option is defined only in a profile that this job does not use. */
public final class Fc10UndefinedSkip extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) {
        says("The plugin found 1 problem before it obtained a token:", "Use true or false.");
        matches("Option skip \\(POM org.example:my-product, line \\d+\\): it uses a property that has no value\\.");
    }
}
