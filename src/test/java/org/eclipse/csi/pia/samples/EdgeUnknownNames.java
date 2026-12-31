package org.eclipse.csi.pia.samples;

import java.io.IOException;

/** Names that the plugin does not know, or that stand at a wrong place. Maven itself would pass over all of them. */
public final class EdgeUnknownNames extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        sbom("target/bom.json", "my-product", "1.1.0");
        sbom("engine/target/bom.json", "engine", "1.1.0");
        sbom("tck/target/bom.json", "tck", "1.1.0");
    }

    @Override
    protected void check(int build) {
        for (String element : new String[] {"skipp", "file", "skip"}) {
            matches("Element <" + element + "> \\(POM org.example:engine, line \\d+\\): the plugin does not know this"
                    + " name here\\.");
        }
        matches("Element <file> \\(POM org.example:engine, line \\d+\\): it occurs twice in one <sbom>\\.");
        matches("Element <sbom> \\(POM org.example:engine, line \\d+\\): a text stands directly inside of it\\.");
        says("Known are: allowHttpOnLoopback, ", "Known are: sbom.", "Known are: file, productName, ");
        if (build == 2) {
            problems(8);
            return;
        }
        problems(13);
        says(
                "Property pia.enabled (command line): the command line cannot set the option enabled.",
                "Write <enabled> into the configuration",
                "Property pia.endpoint (command line): the command line cannot set the option endpoint.",
                "or set the environment variable PIA_ENDPOINT.",
                "Property pia.skpi (command line): the plugin does not know this name.",
                "Known are: pia.allowHttpOnLoopback, ");
        matches("Element <productname> \\(POM org.example:tck, line \\d+\\)");
        matches("Element <sboms> \\(POM org.example:tck, line \\d+\\): a text stands directly inside of it\\.");
    }
}
