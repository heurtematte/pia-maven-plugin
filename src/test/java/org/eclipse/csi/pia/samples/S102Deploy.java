package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;
import org.eclipse.csi.pia.mock.MockAnswer;

/** Story 1, scenario 2: a build publishes the SBOM of the CycloneDX Maven plugin in the phase {@code deploy}. */
public final class S102Deploy extends Sample {
    private static final String DEPLOYED = "target/deployed/org/example/my-product/1.1.0/my-product-1.1.0.pom";

    @Override
    protected void prepare(int build) throws IOException {
        if (build == 2) { // The CycloneDX Maven plugin writes nothing if the project is not deployed.
            sbom("target/bom.json", "my-product", "1.1.0");
        }
        if (build == 4) {
            Files.delete(folder().resolve(DEPLOYED));
            mock().answerUploads(MockAnswer.of(401, "{\"detail\": \"Not authorized\"}"));
        }
    }

    @Override
    protected void check(int build) throws IOException {
        switch (build) {
            case 1 -> {
                sent("my-product", "1.1.0", "target/bom.json");
                saysInOrder(":makeBom (", ":deploy (default-deploy)", "Publishing 1 SBOM to PIA", "Accepted by PIA");
            }
            case 2 -> {
                sent("my-product", "1.1.0", "target/bom.json");
                says("Skipping artifact deployment", "Accepted by PIA");
            }
            case 3 -> {
                says("Step \"obtain a token\" failed.", "PIA_ID_TOKEN", "BUILD FAILURE");
                saysNot(":deploy (");
            }
            case 4 -> {
                sent("my-product", "1.1.0", "target/bom.json");
                saysInOrder(":deploy (default-deploy)", "Step \"send the SBOM to PIA\" failed.", "not published");
                if (!Files.exists(folder().resolve(DEPLOYED))) {
                    problem("the artifacts have not been deployed before");
                }
            }
            default -> {
                sent("my-product", "1.1.0", "target/bom.json");
                says("Accepted by PIA");
                saysNot(":makeBom (", ":deploy (");
            }
        }
    }
}
