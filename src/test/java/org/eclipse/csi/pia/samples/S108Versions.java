package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.util.List;

/** Story 1, scenario 8: PIA receives every version of CycloneDX unchanged, also one that the plugin does not know. */
public final class S108Versions extends Sample {
    private static final List<String> VERSIONS = List.of("1.4", "1.5", "1.6", "1.7", "9.9");

    @Override
    protected void prepare(int build) throws IOException {
        for (String version : VERSIONS) {
            sbom("sbom/" + version + ".json", "with-" + version, "1.1.0", version);
        }
    }

    @Override
    protected void check(int build) throws IOException {
        for (String version : VERSIONS) {
            sent("with-" + version, "1.1.0", "sbom/" + version + ".json");
            says("CycloneDX \"" + version + "\"");
        }
        saysInOrder("CycloneDX \"9.9\"", "Sending SBOM 1 of 5", "Sending SBOM 5 of 5");
    }
}
