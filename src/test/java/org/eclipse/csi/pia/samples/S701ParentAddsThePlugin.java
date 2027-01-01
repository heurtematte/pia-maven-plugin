package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

/** Story 7, scenario 1: a parent POM that already creates the SBOMs gets the plugin in its version 2. A project that only changes the version of its parent builds as before. */
public final class S701ParentAddsThePlugin extends Sample {
    @Override
    protected void prepare(int build) throws IOException {
        String pom = Files.readString(folder().resolve("pom.xml"));
        write("pom.xml", pom.replace("<version>1</version>", "<version>" + build + "</version>"));
    }

    @Override
    protected void check(int build) throws IOException {
        List<String> goals = messages()
                .lines()
                .filter(line -> line.matches("\\[INFO] --- .*"))
                .toList();
        expect(goals.stream().anyMatch(line -> line.contains(":makeBom ")), "no SBOM was created: " + goals);
        String others = String.join(
                "\n", goals.stream().filter(line -> !line.contains("pia")).toList());
        if (build == 1) {
            expect(goals.stream().noneMatch(line -> line.contains("pia")), "the plugin runs already: " + goals);
            write("goals.txt", others);
        } else {
            says("The publication of SBOMs is not enabled for this project.");
            expect(others.equals(Files.readString(folder().resolve("goals.txt"))), "other goals run now: " + goals);
        }
    }
}
