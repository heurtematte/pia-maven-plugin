package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.util.List;
import org.eclipse.csi.pia.mock.MockPia;

/** 003, FR-006: nobody sets an audience, so the plugin requests a token for the host of the address. */
public final class EdgeAudienceFromEndpoint extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        tokenRequests(1);
        sent("my-product", "1.1.0", "target/bom.json");
        saysNot("names another host");
        String host = build == 1 ? "pia.example.org" : "127.0.0.1";
        says("  Audience: \"" + host + "\" (host of the endpoint)");
        List<String> audiences = mock().tokenRequests().stream()
                .map(MockPia.TokenRequest::audience)
                .toList();
        expect(audiences.equals(List.of(host)), "tokens were requested for " + audiences);
        if (build == 1) {
            says("BUILD SUCCESS");
        } else {
            saysInOrder(
                    "The server answered with the status 401.",
                    "does not expect the audience \"127.0.0.1\". It is the host of the address",
                    "set <audience> or PIA_AUDIENCE");
        }
    }
}
