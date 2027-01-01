package org.eclipse.csi.pia.project;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the settings and the commands out of the files in {@code docs/examples/}, so that the tests use what a project
 * copies: publication-job.md, "How the examples are tested".
 */
public final class Examples {
    private static final Path DOCS = Path.of("docs");
    private static final Pattern DIR = Pattern.compile("dir\\('([\\w/]+)'\\) \\{");
    private static final Pattern CREDENTIALS = Pattern.compile(
            "withCredentials\\(\\[string\\(credentialsId: '[\\w-]+', variable: 'PIA_ID_TOKEN'\\)\\]\\) \\{");

    private Examples() {}

    /** A platform with a documented publication job. */
    public enum Platform {
        GITHUB_ACTIONS("github-actions.yml", "github-actions.md"),
        GITLAB_CI("gitlab-ci.yml", "gitlab-ci.md"),
        JENKINS("Jenkinsfile", "jenkins.md"),
        OTHER("other-platform.sh", "other-platforms.md");

        private final String file;
        private final String page;

        Platform(String file, String page) {
            this.file = file;
            this.page = page;
        }

        public String file() {
            return file;
        }

        public String example() {
            return Examples.example(file);
        }

        public String page() {
            return Examples.page(page);
        }
    }

    /** What one step of a publication job does. */
    public enum Kind {
        /** Deletes everything in the folder. */
        CLEAN,
        /** Puts the reviewed commit into the folder. */
        CHECKOUT,
        /** Unpacks the files of the build job in the folder. */
        FILES,
        /** Runs commands in the folder. */
        COMMANDS
    }

    /**
     * One step. The folder begins at the place that belongs to the job.
     *
     * @param token whether the platform supplies the token only to this step, in the variable {@code PIA_ID_TOKEN}
     */
    public record Step(Kind kind, String folder, String commands, boolean token) {
        static Step of(Kind kind, String folder) {
            return new Step(kind, folder, "", false);
        }
    }

    public static String example(String file) {
        return read(DOCS.resolve("examples").resolve(file));
    }

    public static String page(String file) {
        return read(DOCS.resolve(file));
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The version of the plugin that the examples name. */
    public static String pluginVersion() {
        Matcher version = Pattern.compile("pia-maven-plugin</artifactId>\\s*<version>([^<]+)</version>")
                .matcher(example("project-pom.xml"));
        if (!version.find()) {
            throw new IllegalStateException("the example names no version of the plugin");
        }
        return version.group(1);
    }

    /** The steps of the publication job, in the text of an example. */
    public static List<Step> steps(Platform platform, String text) {
        return switch (platform) {
            case GITHUB_ACTIONS -> gitHubSteps(text, "publish-sbom");
            case GITLAB_CI -> gitLabSteps(Yaml.map(Yaml.parse(text), "publish-sbom"));
            case JENKINS -> jenkinsSteps(text);
            case OTHER ->
                List.of(
                        Step.of(Kind.CHECKOUT, "checkout"),
                        Step.of(Kind.FILES, "files"),
                        new Step(Kind.COMMANDS, "", text, false));
        };
    }

    /** The steps of the first job for a staged release, which copies the released SBOMs. */
    public static List<Step> stagedSteps(String text) {
        return gitHubSteps(text, "released-sboms");
    }

    private static List<Step> gitHubSteps(String text, String job) {
        List<Step> steps = new ArrayList<>();
        for (Object step : Yaml.list(Yaml.map(Yaml.map(Yaml.parse(text), "jobs"), job), "steps")) {
            String action = Yaml.value(step, "uses").toString().replaceFirst("@.*", "");
            String commands = Yaml.value(step, "run").toString();
            if (action.equals("actions/checkout")) {
                steps.add(Step.of(Kind.CHECKOUT, "work"));
            } else if (action.equals("actions/download-artifact")) {
                // Without a path, the action unpacks into the checkout.
                String path = Yaml.value(Yaml.map(step, "with"), "path").toString();
                steps.add(Step.of(Kind.FILES, path.isEmpty() ? "work" : path.replace("${{ runner.temp }}", "temp")));
            } else if (!commands.isEmpty()) {
                steps.add(new Step(Kind.COMMANDS, "work", commands, false));
            } else if (!List.of("actions/setup-java", "actions/upload-artifact").contains(action)) {
                throw new IllegalArgumentException("an unknown step: " + step);
            }
        }
        return steps;
    }

    /** The runner calls all commands of a job in one shell. The commands of this example fetch the files themselves. */
    static List<Step> gitLabSteps(Map<String, Object> job) {
        List<String> commands = new ArrayList<>();
        Yaml.list(job, "before_script").forEach(entry -> commands.add(entry.toString()));
        Yaml.list(job, "script").forEach(entry -> commands.add(entry.toString()));
        return List.of(
                Step.of(Kind.CHECKOUT, "builds/my-product"),
                new Step(Kind.COMMANDS, "builds/my-product", String.join("\n", commands), false));
    }

    /** Knows only those steps of Jenkins that the example uses. */
    private static List<Step> jenkinsSteps(String text) {
        List<Step> steps = new ArrayList<>();
        Deque<String> blocks = new ArrayDeque<>();
        List<String> lines = text.substring(text.indexOf("\n      steps {", text.indexOf("beforeAgent true")))
                .lines()
                .map(String::strip)
                .toList();
        for (int i = 2; !blocks.isEmpty() || !lines.get(i).equals("}"); i++) {
            String line = lines.get(i);
            String folder = String.join(
                    "/",
                    blocks.stream()
                            .filter(block -> !block.equals("credentials"))
                            .toList());
            folder = folder.isEmpty() ? "workspace" : "workspace/" + folder;
            Matcher dir = DIR.matcher(line);
            if (dir.matches()) {
                blocks.addLast(dir.group(1));
            } else if (CREDENTIALS.matcher(line).matches()) {
                blocks.addLast("credentials");
            } else if (line.equals("}")) {
                blocks.removeLast();
            } else if (line.equals("deleteDir()")) {
                steps.add(Step.of(Kind.CLEAN, folder));
            } else if (line.equals("checkout scm")) {
                steps.add(Step.of(Kind.CHECKOUT, folder));
            } else if (line.equals("unstash 'sboms'")) {
                steps.add(Step.of(Kind.FILES, folder));
            } else if (line.equals("sh '''")) {
                StringBuilder commands = new StringBuilder();
                while (!lines.get(++i).equals("'''")) {
                    commands.append(lines.get(i)).append('\n');
                }
                steps.add(new Step(
                        Kind.COMMANDS, folder, betweenQuotes(commands.toString()), blocks.contains("credentials")));
            } else if (!line.isEmpty() && !line.startsWith("//")) {
                throw new IllegalArgumentException("an unknown step: " + line);
            }
        }
        return steps;
    }

    /** What Groovy makes of a text between three single quotes. */
    private static String betweenQuotes(String text) {
        String joined = text.replace("\\\n", "");
        if (joined.contains("\\")) {
            throw new IllegalArgumentException("a backslash that Groovy changes: " + joined);
        }
        return joined;
    }

    /**
     * The example with the last step that its page shows for the dedicated POM. The block on the page begins with the
     * same line as the step in the example.
     */
    public static String withDedicatedPom(Platform platform) {
        String text = platform.example();
        String block = dedicatedStep(platform.page());
        String first = block.substring(0, block.indexOf('\n')).strip();
        List<String> lines = text.lines().toList();
        List<Integer> places = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).strip().equals(first)) {
                places.add(i);
            }
        }
        if (places.size() != 1) {
            throw new IllegalArgumentException("not exactly one step begins with: " + first);
        }
        int begin = places.get(0);
        int indentation = indentation(lines.get(begin));
        int end = begin + 1;
        while (end < lines.size() && (lines.get(end).isBlank() || indentation(lines.get(end)) >= indentation)) {
            end++;
        }
        List<String> result = new ArrayList<>(lines.subList(0, begin));
        block.lines()
                .map(line -> line.isBlank() ? "" : " ".repeat(indentation) + line)
                .forEach(result::add);
        result.addAll(lines.subList(end, lines.size()));
        return String.join("\n", result) + "\n";
    }

    /** The first block of code below the heading about the dedicated POM that contains a call of Maven. */
    private static String dedicatedStep(String page) {
        int heading = page.indexOf("\n## With the dedicated POM\n");
        if (heading < 0) {
            throw new IllegalArgumentException("the page has no part about the dedicated POM");
        }
        Matcher block = Pattern.compile("^```\\w*\\n(.*?)^```$", Pattern.MULTILINE | Pattern.DOTALL)
                .matcher(page.substring(heading));
        while (block.find()) {
            if (block.group(1).contains("mvn ")) {
                return block.group(1);
            }
        }
        throw new IllegalArgumentException("the page does not show the last step with the dedicated POM");
    }

    private static int indentation(String line) {
        return line.length() - line.stripLeading().length();
    }
}
