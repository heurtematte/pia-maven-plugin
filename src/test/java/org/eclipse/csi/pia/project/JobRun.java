package org.eclipse.csi.pia.project;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.eclipse.csi.pia.mock.MockGitLab;
import org.eclipse.csi.pia.project.Examples.Platform;
import org.eclipse.csi.pia.project.Examples.Step;

/**
 * Runs the steps of a documented publication job on this computer, in folders that lie to each other like those of its
 * platform. What the platform does itself, such as the checkout, happens here in the simplest way.
 */
public final class JobRun {
    /** An invented token of GitLab for its own interface. */
    private static final String JOB_TOKEN = "invented-job-token";

    /** How the runner of GitLab calls the commands (shells/bash.go in its source code). */
    private static final String GITLAB_RUNNER = """
            if set -o | grep pipefail > /dev/null; then set -o pipefail; fi
            set -o errexit
            : | eval "$COMMANDS"
            """;

    private final Platform platform;
    private final Path root;
    private final Map<String, String> environment = new TreeMap<>();
    private Path repository;
    private Path files;
    private MockGitLab gitLab;
    private String shell = "sh";
    private String token = "invented-token";

    /** @param root an empty folder for everything that belongs to the job */
    public JobRun(Platform platform, Path root) throws IOException {
        this.platform = platform;
        this.root = root;
        for (String folder : List.of("bin", "home", "tmp", "temp")) {
            Files.createDirectories(root.resolve(folder));
        }
        // The first program is the stand-in for the command of a platform that the plugin does not know.
        program("get-id-token", "printf '%s\\n' \"$INVENTED_TOKEN\"");
        environment.put(
                "PATH",
                root.resolve("bin") + ":" + Path.of(System.getProperty("java.home"), "bin") + ":"
                        + System.getenv("PATH"));
        environment.put("JAVA_HOME", System.getProperty("java.home"));
        environment.put("HOME", root.resolve("home").toString());
        environment.put("TMPDIR", root.resolve("tmp").toString());
        environment.putAll(
                switch (platform) {
                    case GITHUB_ACTIONS ->
                        Map.of(
                                "GITHUB_WORKSPACE", place("work"),
                                "RUNNER_TEMP", place("temp"),
                                "GITHUB_REF_NAME", "v1.1.0");
                    case GITLAB_CI ->
                        Map.of(
                                "CI_PROJECT_DIR", place("builds/my-product"),
                                "CI_PROJECT_ID", "42",
                                "CI_PIPELINE_ID", "7",
                                "CI_JOB_TOKEN", JOB_TOKEN,
                                "CI_COMMIT_TAG", "v1.1.0");
                    case JENKINS -> Map.of("WORKSPACE", place("workspace"), "TAG_NAME", "v1.1.0");
                    case OTHER -> Map.of("checkout", place("checkout"), "files", place("files"), "version", "1.1.0");
                });
    }

    private String place(String folder) {
        return root.resolve(folder).toString();
    }

    /** Names the folder with the reviewed commit. */
    public JobRun repository(Path folder) {
        repository = folder;
        return this;
    }

    /** Names the folder with the files that the build job hands over. */
    public JobRun files(Path folder) {
        files = folder;
        return this;
    }

    /** Takes this server for GitLab, in place of one with a single build job. */
    public JobRun gitLab(MockGitLab server) {
        gitLab = server;
        return this;
    }

    /** Names the shell. GitHub Actions always takes Bash. */
    public JobRun shell(String name) {
        shell = name;
        return this;
    }

    public JobRun token(String value) {
        token = value;
        return this;
    }

    public JobRun variable(String name, String value) {
        environment.put(name, value);
        return this;
    }

    /** Writes a small program that the commands find before every other one with this name. */
    public JobRun program(String name, String commands) throws IOException {
        Path file = root.resolve("bin").resolve(name);
        Files.writeString(file, "#!/bin/sh\n" + commands + "\n");
        if (!file.toFile().setExecutable(true)) {
            throw new IOException(file + " cannot be made executable");
        }
        return this;
    }

    /** The folder of the checkout, as soon as the job has made it. */
    public Path checkout() {
        return root.resolve(
                switch (platform) {
                    case GITHUB_ACTIONS -> "work";
                    case GITLAB_CI -> "builds/my-product";
                    case JENKINS -> "workspace/checkout";
                    case OTHER -> "checkout";
                });
    }

    /** Everything that the commands have printed. */
    public String output() {
        Path log = root.resolve("output");
        try {
            return Files.exists(log) ? Files.readString(log) : "";
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Runs the steps until one of them fails, and returns its exit code. */
    public int run(List<Step> steps) throws IOException, InterruptedException {
        if (platform != Platform.GITLAB_CI || gitLab != null) {
            return runAll(steps);
        }
        try (MockGitLab server = new MockGitLab(JOB_TOKEN)) {
            gitLab = server.job(MockGitLab.job(1, "build").withArchive(MockGitLab.archive(files)));
            return runAll(steps);
        } finally {
            gitLab = null;
        }
    }

    private int runAll(List<Step> steps) throws IOException, InterruptedException {
        for (Step step : steps) {
            Path folder = root.resolve(step.folder());
            switch (step.kind()) {
                case CLEAN -> delete(folder);
                case CHECKOUT -> copy(repository, folder);
                case FILES -> copy(files, folder);
                case COMMANDS -> {
                    Process process = start(step);
                    if (!process.waitFor(5, TimeUnit.MINUTES)) {
                        process.destroyForcibly();
                        throw new IOException("the commands do not end: " + output());
                    }
                    if (process.exitValue() != 0) {
                        return process.exitValue();
                    }
                }
            }
        }
        return 0;
    }

    /** Starts the commands of a step in a group of processes of their own. */
    Process start(Step step) throws IOException {
        Path script = Files.createTempFile(root, "step", ".sh");
        Files.writeString(script, platform == Platform.GITLAB_CI ? GITLAB_RUNNER : step.commands());
        List<String> command = switch (platform) {
            case GITHUB_ACTIONS -> List.of("bash", "-e");
            case JENKINS -> List.of(shell, "-xe");
            case GITLAB_CI, OTHER -> List.of(shell);
        };
        ProcessBuilder builder = new ProcessBuilder(Stream.of(List.of("setsid"), command, List.of(script.toString()))
                .flatMap(List::stream)
                .toList());
        builder.directory(root.resolve(step.folder()).toFile());
        builder.redirectErrorStream(true);
        builder.redirectOutput(
                ProcessBuilder.Redirect.appendTo(root.resolve("output").toFile()));
        builder.environment().clear();
        builder.environment().putAll(environment);
        switch (platform) {
            case GITHUB_ACTIONS -> {}
            case GITLAB_CI -> {
                builder.environment().put("COMMANDS", step.commands());
                builder.environment().put("CI_API_V4_URL", gitLab.address());
                builder.environment().put("PIA_ID_TOKEN", token);
            }
            case JENKINS -> {
                if (step.token()) {
                    builder.environment().put("PIA_ID_TOKEN", token);
                }
            }
            case OTHER -> builder.environment().put("INVENTED_TOKEN", token);
        }
        return builder.start();
    }

    /** Copies a folder with its links, over what is already there. */
    public static void copy(Path from, Path to) throws IOException {
        Files.createDirectories(to);
        try (Stream<Path> all = Files.walk(from)) {
            for (Path file : all.skip(1).toList()) {
                Path copy = to.resolve(from.relativize(file).toString());
                if (Files.isSymbolicLink(file)) {
                    Files.createSymbolicLink(copy, Files.readSymbolicLink(file));
                } else if (Files.isDirectory(file)) {
                    Files.createDirectories(copy);
                } else {
                    Files.write(
                            copy,
                            Files.readAllBytes(file),
                            StandardOpenOption.CREATE,
                            StandardOpenOption.WRITE,
                            StandardOpenOption.TRUNCATE_EXISTING);
                }
            }
        }
    }

    private static void delete(Path folder) throws IOException {
        if (Files.exists(folder, LinkOption.NOFOLLOW_LINKS)) {
            try (Stream<Path> all = Files.walk(folder)) {
                all.sorted(Comparator.reverseOrder()).forEach(file -> {
                    try {
                        Files.delete(file);
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                });
            }
        }
        Files.createDirectories(folder);
    }
}
