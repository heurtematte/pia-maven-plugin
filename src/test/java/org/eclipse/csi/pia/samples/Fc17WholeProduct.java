package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** FC-17: a project in another repository has the root POM of a product as its parent. This POM lists its SBOM under a name. */
public final class Fc17WholeProduct extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.1.0", "target/bom.json");
        matches("The product name from POM org.example:whole-product, line \\d+ is ignored\\.");
        says("Product \"my-product\" (artifactId of org.example:my-product)");
    }
}
