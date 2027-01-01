package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.eclipse.csi.pia.project.Examples;
import org.eclipse.csi.pia.project.Examples.Platform;
import org.eclipse.csi.pia.project.JobRun;

/**
 * SEC-007b: somebody has replaced a version of the plugin on GitHub Packages. The list of checksums is written with the
 * commands of docs/security.md, "Write the list of checksums".
 *
 * <ol>
 *   <li>With the complete list, the right plugin runs, and the job stops for the replaced one.
 *   <li>The list names an older version of the plugin: the job stops.
 *   <li>There is no list: the job stops.
 *   <li>The list has only the two lines of the plugin, as in step 3 of the page: Maven stops for the replaced plugin.
 *   <li>The check in step 2 stops and names the wrong checksum. If the list has another name, it goes on.
 *   <li>Without the two properties for the list, the replaced plugin runs.
 * </ol>
 */
public final class Sec007bReplacedPlugin extends JobSample {
    private static final String LIST = "reviewed/.mvn/checksums.sha1";
    private static final String SETTINGS = "reviewed/.mvn/publish-settings.xml";
    private static final String ZEROS = "0".repeat(40);

    @Override
    protected void prepare(int build) throws IOException {
        example("project-pom.xml", "reviewed/pom.xml");
        write(SETTINGS, settingsExample("github-packages/publish-settings.xml"));
        write("reviewed/.mvn/groupId-github.txt", Examples.example("github-packages/groupId-github.txt"));
        write(LIST, theBeginning());
        sbom("files/target/bom.json", "my-product", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        List<String> steps = commandsOfThePage();
        switch (build) {
            case 1 -> {
                String list = record(steps);
                write(LIST, list);
                expect(!job(true).contains(TRACE), "foreign code ran");
                sent("my-product", "1.1.0", "files/target/bom.json");

                replaceThePlugin();
                expect(!job(false).contains(TRACE), "the replaced plugin ran");
                begun(1);
            }
            case 2 -> {
                write(LIST, record(steps).replace(SetupRepositories.TEST_VERSION, "1.0.0-beta.0"));
                replaceThePlugin();
                expect(!job(false).contains(TRACE), "the replaced plugin ran");
                begun(0);
            }
            case 3 -> {
                Files.delete(folder().resolve(LIST));
                expect(!job(false).contains(TRACE), "the plugin ran without a list");
                begun(0);
            }
            case 4 -> {
                replaceThePlugin();
                String output = commands("reviewed", steps.subList(1, 2), false).output();
                expect(!output.contains(TRACE), "the replaced plugin ran");
                expect(output.contains("pia-maven-plugin"), "the message does not name the plugin");
            }
            case 5 -> {
                String output = commands("reviewed", steps.subList(0, 1), false).output();
                expect(output.contains(ZEROS), "the message does not name the 40 zeros");

                write("reviewed/.mvn/other.sha1", theBeginning());
                Files.delete(folder().resolve(LIST));
                output = commands("reviewed", steps.subList(0, 1), true).output();
                expect(!output.contains(ZEROS), "Maven has used the list");
            }
            default -> {
                replaceThePlugin();
                String settings = Files.readString(folder().resolve(SETTINGS));
                String property = "<aether.artifactResolver.postProcessor.trustedChecksums>";
                write(SETTINGS, replace(settings, property + "true", property + "false"));
                expect(job(true).contains(TRACE + ": another plugin"), "the list was not necessary");
            }
        }
    }

    /** The three lines of step 1. The GitHub Release supplies the first two. */
    private String theBeginning() throws IOException {
        List<String> lines = new ArrayList<>();
        for (String line :
                Examples.example("github-packages/checksums.sha1").lines().toList()) {
            String path = line.substring(line.indexOf("  ") + 2);
            if (path.contains("pia-maven-plugin")) {
                String file = path.replace(Examples.pluginVersion(), SetupRepositories.TEST_VERSION);
                lines.add(Files.readString(gitHub().resolve(file + ".sha1")) + "  " + file);
            } else {
                expect(line.startsWith(ZEROS + "  "), "the third line has another checksum");
                lines.add(withTheVersionOfTheHelpPlugin(line));
            }
        }
        expect(lines.size() == 3, "the example has " + lines.size() + " lines");
        return String.join("\n", lines) + "\n";
    }

    /** Steps 2 to 4 of the page, and the comparison of step 5. */
    private String record(List<String> steps) throws IOException {
        commands("reviewed", steps.subList(0, 1), false);
        JobRun job = commands("reviewed", steps.subList(1, 3), true);
        expect(!job.output().contains(TRACE), "foreign code ran");
        begun(0);

        List<String> list = Files.readAllLines(job.checkout().resolve(".mvn/checksums.sha1"));
        expect(list.containsAll(theBeginning().lines().toList()), "a line has changed: " + list);
        expect(
                list.stream()
                                .filter(line -> line.contains("/pia-maven-plugin/"))
                                .count()
                        == 2,
                "another line for the plugin: " + list);
        expect(list.size() > 3, "no line was added: " + list);
        return String.join("\n", list) + "\n";
    }

    /** The three calls of Maven, with the test version of the plugin and the version of the other plugin in the POM. */
    private static List<String> commandsOfThePage() throws IOException {
        String page = Examples.page("security.md");
        String part = page.substring(page.indexOf("#### Write the list of checksums"));
        part = part.substring(0, part.indexOf("\n## "));
        Matcher block = Pattern.compile("(?s)```sh\\n(.*?)```").matcher(part);
        List<String> commands = new ArrayList<>();
        while (block.find()) {
            commands.add(withTheVersionOfTheHelpPlugin(withTheTestVersion(block.group(1))));
        }
        if (commands.size() != 3) {
            throw new IllegalArgumentException("the page shows " + commands.size() + " commands");
        }
        return commands;
    }

    private static String withTheTestVersion(String text) {
        return text.replace(
                "pia-maven-plugin:" + Examples.pluginVersion() + ":",
                "pia-maven-plugin:" + SetupRepositories.TEST_VERSION + ":");
    }

    private static String withTheVersionOfTheHelpPlugin(String text) throws IOException {
        return text.replaceAll(
                "(maven-help-plugin[:/-])\\d[\\d.]*\\d", "$1" + SetupParent.version("maven-help-plugin"));
    }

    private void replaceThePlugin() throws IOException {
        String settings = Files.readString(folder().resolve(SETTINGS));
        write(
                SETTINGS,
                replace(
                        settings,
                        gitHub().toUri().toString(),
                        gitHubReplaced().toUri().toString()));
    }

    private String job(boolean succeeds) throws IOException {
        String text = withFilter(withTheTestVersion(Platform.OTHER.example()), "github");
        return job(Platform.OTHER, text, "reviewed", "files", succeeds);
    }
}
