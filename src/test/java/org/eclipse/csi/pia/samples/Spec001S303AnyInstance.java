package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.util.List;
import org.eclipse.csi.pia.mock.Tokens;

/** 001, Story 3, scenario 3: the configuration is the same for every instance. The plugin knows no issuer. */
public final class Spec001S303AnyInstance extends Sample {
    private static final List<String> ISSUERS =
            List.of("https://token.example.org", "https://ci.example.com/oidc", "https://10.0.0.7:8443/a/b");

    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        String token = Tokens.jwt(
                "{\"alg\":\"ES256\"}",
                "{\"iss\":\"" + ISSUERS.get(build - 1) + "\",\"aud\":\"pia.example.org\",\"exp\":4102444800,\"sub\":\""
                        + Tokens.KNOWN_WORKLOAD + "\"}");
        secretFile("ci/token", token, token);
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.1.0", "target/bom.json");
        nowhere(ISSUERS.get(build - 1));
    }
}
