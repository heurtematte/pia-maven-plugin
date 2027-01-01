package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.util.List;

/** SEC-006a: a proxy that offers a safer login than Basic does not get the password in readable form. */
public final class Sec006aProxyOffersDigest extends Sample {
    private static final String DIGEST = "Proxy-Authenticate: Digest realm=\"x\", nonce=\"1\"";
    private static final String BASIC = "Proxy-Authenticate: Basic realm=\"x\"";
    private static final String NTLM = "Proxy-Authenticate: NTLM";
    private static final List<String[]> OFFERS = List.of(
            new String[] {DIGEST}, new String[] {NTLM}, new String[] {DIGEST, BASIC}, new String[] {BASIC, NTLM});

    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        login("somebody", "Proxy-7f3a91c4");
        leaveOut("sec-006a-proxy-offers-digest.xml");
        proxy().requireLogin("somebody:Proxy-7f3a91c4").offer(OFFERS.get(build - 1));
    }

    @Override
    protected void check(int build) throws IOException {
        proxyRequests("sec-006a-proxy-offers-digest.pia.example.org:443");
        expect(
                proxy().requests().stream().noneMatch(request -> request.contains("Proxy-Authorization")),
                "the proxy has received a login");
        saysInOrder(
                "Category: transport error. There is no complete answer: the proxy asks for a login.",
                "has answered with the status 407.",
                "It offers \""
                        + List.of("Digest", "NTLM", "Digest, Basic", "Basic, NTLM")
                                .get(build - 1) + "\". "
                        + (build <= 2
                                ? "The plugin supports only the method Basic, so it has not sent the password."
                                : "The password was not sent. With Basic, it would travel in readable form"),
                "No server has received the token.",
                build <= 2
                        ? "What to do next: Use a proxy that offers Basic or needs no login."
                        : "To allow it, start Maven with -Djdk.http.auth.tunneling.disabledSchemes=, with nothing behind the"
                                + " equals sign. Note that the password then travels to the proxy in readable form.");
    }
}
