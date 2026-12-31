package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import org.eclipse.csi.pia.mock.Tokens;

/** Story 2, scenario 4: only PIA decides about an expired token and an unknown identity. */
public final class S204RefusedIdentity extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        Instant expires = Instant.now().plus(Duration.ofMinutes(build == 1 ? -10 : 10));
        String token = Tokens.token(build == 1 ? Tokens.KNOWN_WORKLOAD : "another", expires, "pia.example.org");
        secretFile("ci/token", token, token);
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.1.0", "target/bom.json");
        saysInOrder(
                "Step \"send the SBOM to PIA\" failed.",
                "Result: not published.",
                "The server answered with the status 401.",
                "Explanation of the server: \"" + (build == 1 ? "Token has expired" : "Unknown workload"),
                "Possible causes:",
                "the token is invalid or has expired",
                "does not expect the audience",
                "does not accept the platform, the instance, the repository, the project or the event",
                "PIA cannot reach the token service",
                "no product is registered under exactly the name \"my-product\"",
                "the service behind PIA has refused the SBOM",
                "What to do next: Check each cause, and ask the administrators of PIA with the request ID.");
    }
}
