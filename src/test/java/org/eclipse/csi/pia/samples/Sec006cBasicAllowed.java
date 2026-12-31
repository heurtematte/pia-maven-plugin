package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** SEC-006c: with the property of the JDK, the user has allowed Basic also next to Digest. */
public final class Sec006cBasicAllowed extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        login("somebody", "Proxy-7f3a91c4");
        leaveOut("sec-006c-basic-allowed.xml");
        proxy().requireLogin("somebody:Proxy-7f3a91c4")
                .offer("Proxy-Authenticate: Digest realm=\"x\", nonce=\"1\"", "Proxy-Authenticate: Basic realm=\"x\"");
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.1.0", "target/bom.json");
        String host = "sec-006c-basic-allowed.pia.example.org:443";
        proxyRequests(host, host);
        expect(!proxy().requests().get(0).contains("Proxy-Authorization"), "the first request contains a login");
        expect(
                proxy().requests().get(1).contains("\r\nProxy-Authorization: Basic "),
                "the second request contains no login");
    }
}
