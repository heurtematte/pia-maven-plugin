package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.eclipse.csi.pia.project.Examples;
import org.eclipse.csi.pia.project.Examples.Kind;
import org.eclipse.csi.pia.project.Examples.Platform;
import org.eclipse.csi.pia.project.Examples.Step;
import org.eclipse.csi.pia.project.JobRun;

/**
 * The base of the samples that run a documented publication job with the real Maven: publication-job.md, "How the examples
 * are tested". The build of the Invoker Plugin plays the build job. The commands come from the files in
 * {@code docs/examples/}. Only the address of PIA and that of Maven Central are replaced.
 */
abstract class JobSample extends Sample {
    /** What the foreign code of {@code src/it/setup-repositories/} prints. */
    protected static final String TRACE = "Foreign code ran";

    protected static final String COPY = "find . -type f -path '*/target/bom.json' -exec cp";
    protected static final String COPY_EVERYTHING = "find . -type f -exec cp";

    /** Loads the foreign extension. */
    protected static final String EXTENSIONS = """
            <extensions>
              <extension>
                <groupId>org.example</groupId>
                <artifactId>foreign-code</artifactId>
                <version>1</version>
              </extension>
            </extensions>
            """;

    private static final String MAVEN_CENTRAL = "https://repo.maven.apache.org/maven2";

    /** The folder that plays Maven Central. */
    protected final Path central() {
        return SetupRepositories.central(target());
    }

    /** The folder that plays GitHub Packages, with a test version of this plugin. */
    protected final Path gitHub() {
        return central().resolveSibling("github");
    }

    /** The folder that plays GitHub Packages after somebody has replaced this version. */
    protected final Path gitHubReplaced() {
        return central().resolveSibling("github-replaced");
    }

    /** The folder that plays another repository, with another plugin under the coordinates of this one. */
    protected final Path other() {
        return central().resolveSibling("other");
    }

    /** An example of a settings file. Folders play Maven Central and the other repository. */
    protected final String settingsExample(String file) {
        return replace(Examples.example(file), MAVEN_CENTRAL, central().toUri().toString())
                .replace("https://maven.example.org/releases", other().toUri().toString())
                .replaceAll(
                        "https://maven\\.pkg\\.github\\.com/[^<]+",
                        gitHub().toUri().toString());
    }

    /** The example with the command from docs/security.md that prints the filter file directly before Maven. */
    protected static String withFilter(String text, String repository) {
        Matcher command = Pattern.compile("\\n +(cat \\.mvn/groupId-" + repository + "\\.txt)\\n")
                .matcher(Examples.page("security.md"));
        if (!command.find()) {
            throw new IllegalArgumentException("the page does not show the command");
        }
        Matcher call = Pattern.compile("(?m)^( *)(mvn --batch-mode \\\\)$").matcher(text);
        String changed = text;
        while (call.find()) {
            changed = text.substring(0, call.start()) + call.group(1) + command.group(1) + "\n"
                    + text.substring(call.start());
        }
        if (changed.equals(text)) {
            throw new IllegalArgumentException("no call of Maven");
        }
        return changed;
    }

    /** Writes the settings of the publication job into this folder. */
    protected final void settings(String folder, String mavenCentral) throws IOException {
        write(folder + "/.mvn/publish-settings.xml", settingsText(mavenCentral));
    }

    protected final String settingsText(String mavenCentral) {
        String text = Examples.example("publish/.mvn/publish-settings.xml");
        return replace(text, MAVEN_CENTRAL, mavenCentral);
    }

    /** Replaces a text that has to be there. */
    protected static String replace(String text, String right, String wrong) {
        if (!text.contains(right)) {
            throw new IllegalArgumentException("this text is missing: " + right);
        }
        return text.replace(right, wrong);
    }

    /** Runs the publication job of this example and returns what it has printed. */
    protected final String job(Platform platform, String text, String reviewed, String files, boolean succeeds)
            throws IOException {
        JobRun job = newJob(platform, Files.createTempDirectory(folder(), "job"))
                .repository(folder().resolve(reviewed))
                .files(folder().resolve(files));
        run(job, Examples.steps(platform, text), succeeds);
        return job.output();
    }

    /**
     * Runs commands of a page in the checkout of a project, one block after the other in the same shell.
     *
     * @return the job, with the changed checkout
     */
    protected final JobRun commands(String reviewed, List<String> blocks, boolean succeeds) throws IOException {
        JobRun job = newJob(Platform.OTHER, Files.createTempDirectory(folder(), "commands"))
                .repository(folder().resolve(reviewed));
        run(
                job,
                List.of(
                        new Step(Kind.CHECKOUT, "checkout", "", false),
                        new Step(Kind.COMMANDS, "checkout", "set -eu\n" + String.join("\n", blocks), false)),
                succeeds);
        return job;
    }

    /**
     * Runs the first job for a staged release and returns the folder with the SBOMs that it hands over.
     *
     * @param text the example, perhaps with a change
     */
    protected final String stagedJob(String text, String reviewed, String version, boolean succeeds)
            throws IOException {
        Path root = Files.createTempDirectory(folder(), "staged");
        JobRun job = newJob(Platform.GITHUB_ACTIONS, root)
                .repository(folder().resolve(reviewed))
                .variable("GITHUB_REF_NAME", "v" + version);
        String plugin = "maven-dependency-plugin:";
        String commands = text.replaceAll(plugin + "[\\d.]+", plugin + SetupParent.version("maven-dependency-plugin"));
        run(job, Examples.stagedSteps(commands), succeeds);
        return folder().relativize(root.resolve("temp/released")).toString();
    }

    private JobRun newJob(Platform platform, Path root) throws IOException {
        JobRun job = new JobRun(platform, root)
                .token(token())
                .variable(
                        "MAVEN_OPTS",
                        "-Xmx256m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Dpia.allowHttpOnLoopback=true")
                .program("mvn", "exec '" + Path.of(System.getProperty("maven.home"), "bin/mvn") + "' \"$@\"");
        if (platform == Platform.GITHUB_ACTIONS) {
            job.variable("ACTIONS_ID_TOKEN_REQUEST_URL", address() + "/token?api-version=2.0")
                    .variable("ACTIONS_ID_TOKEN_REQUEST_TOKEN", credential());
        }
        return job;
    }

    private void run(JobRun job, List<Step> steps, boolean succeeds) throws IOException {
        int exit;
        try {
            exit = job.run(steps);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        }
        addOutput(job.output());
        expect((exit == 0) == succeeds, "a job ends with the exit code " + exit);
    }
}
