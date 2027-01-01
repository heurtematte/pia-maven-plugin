package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

/** Story 1, scenario 5: a file that is no SBOM is named with its problem, but never quoted. */
public final class S105BadFiles extends Sample {
    private static final String SECRET = "invented-secret-in-a-wrong-file";

    @Override
    protected void prepare(int build) throws IOException {
        if (build == 1) {
            return; // There is no file at all.
        }
        String secret = "\"" + SECRET + "\"";
        write("sbom/empty.json", "");
        wrongFile("cut", "{\"bomFormat\": \"CycloneDX\", " + secret + ": [" + secret);
        wrongFile("other-format", "{\"spdxVersion\": \"SPDX-2.3\", \"name\": " + secret + "}");
        wrongFile("xml", "<bom xmlns=\"http://cyclonedx.org/schema/bom/1.6\">" + SECRET + "</bom>");
        wrongFile("no-version", "{\"bomFormat\": \"CycloneDX\", \"name\": " + secret + "}");
        Files.createDirectories(folder().resolve("sbom/folder.json"));
    }

    private void wrongFile(String name, String content) throws IOException {
        secretFile("sbom/" + name + ".json", content, SECRET);
    }

    @Override
    protected void check(int build) {
        String correction = "Create this SBOM as CycloneDX JSON before the publication, or select another file";
        if (build == 1) {
            says("The plugin found 1 problem before it obtained a token:", correction);
            says("\"target/bom.json\" (default of the plugin): it does not exist.");
            return;
        }
        says("The plugin found 7 problems before it obtained a token:");
        saysTimes(7, correction);
        for (String name : List.of("missing", "empty", "cut", "other-format", "xml", "no-version", "folder")) {
            matches("\\d\\. \"sbom/" + name + "\\.json\" \\(POM org\\.example:my-product, line \\d+\\): .+\\.$");
        }
        says("it does not exist", "it is a folder", "(bomFormat)", "(specVersion)");
    }
}
