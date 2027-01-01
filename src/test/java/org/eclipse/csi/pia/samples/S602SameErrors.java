package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Story 6, scenario 2: for each kind of input error, a dry run and then a publication fail with the same message. */
public final class S602SameErrors extends Sample {
    private static final List<String> PROJECTS = List.of(
            "values",
            "address",
            "files",
            "nothing-selected",
            "twice",
            "other-product",
            "unknown-element",
            "different-connections",
            "trace");

    private static final Map<String, String> EXPECTED = Map.of(
            "values", "found 3 problems",
            "address", "Option endpoint: it is not set.",
            "files", "found 4 problems",
            "nothing-selected", "no project of this build selects an SBOM",
            "twice", "this is the same file",
            "other-product", "the SBOM states the name \"my-product\"",
            "unknown-element", "Element <dryrun>",
            "different-connections", "Option audience: this build has different values for it",
            "trace", "Java property jdk.httpclient.HttpClient.log");

    @Override
    protected void prepare(int build) throws IOException {
        String project = PROJECTS.get((build - 1) / 2);
        sbom(project + "/target/bom.json", project.equals("other-product") ? "my-product" : project, "1.1.0");
        sbom(project + "/api/target/bom.json", "api", "1.1.0");
        sbom("twice/bom.json", "twice", "1.1.0");
        write("files/cut.json", "{ \"bomFormat\": ");
        write("files/xml.json", "<bom/>");
    }

    /** The message of the plugin, without what Maven writes around it. */
    private String message() {
        String output = messages();
        int beginning = output.indexOf("No SBOM was sent.");
        int end = output.indexOf("[Help 1]", beginning);
        return beginning < 0 || end < 0 ? "" : output.substring(beginning, end);
    }

    @Override
    protected void check(int build) throws IOException {
        String project = PROJECTS.get((build - 1) / 2);
        String message = message();
        expect(
                message.contains(EXPECTED.get(project)),
                project + ": the message does not name the mistake: " + message);
        tokenRequests(0);
        Path before = folder().resolve(project + ".txt");
        if (build % 2 == 1) {
            Files.writeString(before, message);
        } else {
            String dryRun = Files.readString(before);
            expect(message.equals(dryRun), project + ": the dry run says something else: " + dryRun);
        }
    }
}
