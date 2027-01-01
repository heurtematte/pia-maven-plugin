package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** 001, Story 2, scenario 2: a trace of Java that would print the token stops the plugin before it obtains one. */
public final class Spec001S202NetworkTrace extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) {
        problems(1);
        says("Java property jdk.httpclient.HttpClient.log: this network trace would print the token.");
        begun(0);
    }
}
