package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** SEC-023a: the certificate is for another host, or from an authority that this Java installation does not know. */
public final class Sec023aUnknownCertificate extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        if (build == 2) {
            proxyRequests("sec-023a-unknown-certificate.pia.example.org:443");
        }
        saysInOrder(
                "Result: not published.",
                "the identity of the server cannot be verified.",
                "Possible causes:",
                "the address is wrong, or another server answers in the place of PIA",
                "the certificate has expired or is for another host",
                "does not know the authority that has issued the certificate, or cannot read its trust store",
                "No server has received the token.",
                "What to do next: First check the option <endpoint>. Add a certificate authority to the Java installation"
                        + " only if it belongs to your own organization or to the operator of this server");
    }
}
