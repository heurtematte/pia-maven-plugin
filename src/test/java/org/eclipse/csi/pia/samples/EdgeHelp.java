package org.eclipse.csi.pia.samples;

/** The goal {@code help} describes the only other goal of the plugin and all its options. */
public final class EdgeHelp extends Sample {
    @Override
    protected void check(int build) {
        says("PIA Maven Plugin", "This plugin has 2 goals:", "pia:help", "pia:publish-sbom");
        says(
                "allowHttpOnLoopback (Default: false)",
                "answerTimeoutSeconds (Default: 120)",
                "audience",
                "connectTimeoutSeconds (Default: 10)",
                "dryRun (Default: false)",
                "enabled (Default: false)",
                "endpoint",
                "latest (Default: true)",
                "productName",
                "productVersion",
                "sboms",
                "skip (Default: false)",
                "skipSnapshots (Default: false)",
                "tokenSource");
    }
}
