package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** SEC-006b: a proxy that offers only Basic gets the login after it has asked for it, in front of PIA and in front of the token service. */
public final class Sec006bProxyOffersBasic extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        login("somebody", "Proxy-7f3a91c4");
        leaveOut("sec-006b-proxy-offers-basic.xml");
        proxy().requireLogin("somebody:Proxy-7f3a91c4");
        if (build == 2) {
            proxy().offer("Proxy-Authenticate: Negotiate", "Proxy-Authenticate: Basic realm=\"x\"");
        }
    }

    @Override
    protected void check(int build) throws IOException {
        sent("my-product", "1.1.0", "target/bom.json");
        String host = "sec-006b-proxy-offers-basic.pia.example.org:443";
        proxyRequests(host, host);
        expect(!proxy().requests().get(0).contains("Proxy-Authorization"), "the first request contains a login");
        expect(
                proxy().requests().get(1).contains("\r\nProxy-Authorization: Basic "),
                "the second request contains no login");
        if (build == 3) {
            tokenRequests(1);
        }
    }
}
