package org.eclipse.csi.pia.samples;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.eclipse.csi.pia.project.Examples;

/**
 * Puts {@code docs/examples/parent-pom.xml} and the parent POMs in {@code src/it/setup-parent/parents/} into the
 * repository of the samples, as if they came from another project. The documented jobs never ask this repository, so what
 * they need goes into the folders of {@link SetupRepositories}. The hooks of both only add files, in any order.
 */
public final class SetupParent {
    /** The modules in {@code docs/examples/staged-release.yml}. */
    static final List<String> STAGED = List.of("my-product", "my-core", "my-api");

    private final Path folder;
    private final Path samples;
    private final Path contributor;
    private final String built;
    private final String port;
    private final SetupRepositories repositories;

    private SetupParent(Map<String, Object> variables) {
        folder = ((File) variables.get("basedir")).toPath();
        samples = Path.of(variables.get("localRepositoryPath").toString());
        contributor = Path.of(variables.get("repository").toString());
        built = variables.get("version").toString();
        port = variables.get("ports").toString().split(",")[0];
        repositories =
                new SetupRepositories(folder.resolveSibling("setup-repositories"), List.of(samples, contributor));
    }

    /** Called by the hook of the folder {@code setup-parent} with the variables of the Invoker Plugin. */
    public static boolean fill(Map<String, Object> variables) throws Exception {
        SetupParent setup = new SetupParent(variables);
        setup.installTheParentPoms();
        setup.addThePlugin(setup.load());
        setup.addTheStagedRelease();
        setup.addTheParentPomOfTheOtherRepository();
        return true;
    }

    /** The version of another plugin, from the main POM. */
    static String version(String plugin) throws IOException {
        Matcher version =
                Pattern.compile("<version\\." + plugin + ">([^<]+)<").matcher(Files.readString(Path.of("pom.xml")));
        if (!version.find()) {
            throw new IOException("the main POM has no version of " + plugin);
        }
        return version.group(1);
    }

    private void installTheParentPoms() throws IOException {
        try (Stream<Path> files = Files.list(folder.resolve("parents"))) {
            for (Path file : files.toList()) {
                String text = Files.readString(file);
                for (String plugin : List.of("cyclonedx-maven-plugin")) {
                    text = text.replace("@version." + plugin + "@", version(plugin));
                }
                install(text.replace("@project.version@", built).replace("@mock.port@", port));
            }
        }
        install(documented(built));
        repositories.write("central", file("my-parent", "7") + ".pom", bytes(documented(Examples.pluginVersion())));
    }

    /** The example. Only the address of PIA and the versions of the plugins are replaced. */
    private String documented(String version) throws IOException {
        return Examples.example("parent-pom.xml")
                .replace("https://pia.example.org", "http://127.0.0.1:" + port + "/${sample}")
                .replaceAll("(<artifactId>pia-maven-plugin</artifactId>\\s*<version>)[^<]+", "$1" + version)
                .replaceAll(
                        "(<artifactId>cyclonedx-maven-plugin</artifactId>\\s*<version>)[^<]+",
                        "$1" + version("cyclonedx-maven-plugin"));
    }

    private void install(String pom) throws IOException {
        Path file = samples.resolve(file(element(pom, "artifactId"), element(pom, "version")) + ".pom");
        Files.createDirectories(file.getParent());
        Files.deleteIfExists(file);
        Files.writeString(file, pom);
    }

    /** Loads the plugin that copies the SBOMs into an empty repository, together with everything that it needs. */
    private Path load() throws IOException, InterruptedException {
        Path loaded = folder.resolve("loaded");
        String repository = "<id>%s</id><url>%s</url>";
        StringBuilder plugins = new StringBuilder();
        for (Map.Entry<String, Path> source :
                Map.of("central", contributor, "samples", samples).entrySet()) {
            plugins.append("<pluginRepository>")
                    .append(repository.formatted(
                            source.getKey(), source.getValue().toUri()))
                    .append("</pluginRepository>");
        }
        String settings = Files.writeString(
                        folder.resolve("load.xml"),
                        "<settings><profiles><profile><id>load</id><pluginRepositories>" + plugins
                                + "</pluginRepositories></profile></profiles>"
                                + "<activeProfiles><activeProfile>load</activeProfile></activeProfiles></settings>")
                .toString();
        Path log = folder.resolve("load.log");
        ProcessBuilder maven = new ProcessBuilder(
                        Path.of(System.getProperty("maven.home"), "bin/mvn").toString(),
                        "--batch-mode",
                        "--settings",
                        settings,
                        "--global-settings",
                        settings,
                        "-Dmaven.repo.local=" + loaded,
                        "org.apache.maven.plugins:maven-dependency-plugin:" + version("maven-dependency-plugin")
                                + ":help")
                .directory(folder.toFile())
                .redirectErrorStream(true)
                .redirectOutput(log.toFile());
        maven.environment().remove("MAVEN_ARGS");
        maven.environment().put("JAVA_HOME", System.getProperty("java.home"));
        Process process = maven.start();
        if (!process.waitFor(5, TimeUnit.MINUTES) || process.exitValue() != 0) {
            process.destroyForcibly();
            throw new IOException("the plugin cannot be loaded: " + Files.readString(log));
        }
        return loaded;
    }

    private void addThePlugin(Path loaded) throws IOException {
        try (Stream<Path> files = Files.walk(loaded)) {
            for (Path file : files.filter(each -> each.toString().matches(".*\\.(jar|pom)"))
                    .toList()) {
                String name = loaded.relativize(file).toString().replace(File.separatorChar, '/');
                repositories.write("central", name, Files.readAllBytes(file));
            }
        }
    }

    /** Version 1.1.0 is complete. The SBOM of the last module of 1.2.0 is missing (FC-44). */
    private void addTheStagedRelease() throws IOException {
        for (String name : STAGED) {
            repositories.write("central", staged(name, "1.1.0"), bytes(released(name, "1.1.0")));
            repositories.write("other", staged(name, "1.1.0"), bytes(abandoned(name)));
            if (!name.equals("my-api")) {
                repositories.write("central", staged(name, "1.2.0"), bytes(released(name, "1.2.0")));
            }
        }
    }

    /** SEC-001c and SEC-001d: this parent POM exists only in the other repository. */
    private void addTheParentPomOfTheOtherRepository() throws IOException {
        repositories.write(
                "other",
                file("company-parent", "1") + ".pom",
                SetupRepositories.pom("org.example", "company-parent", "1", "<packaging>pom</packaging>"));
    }

    /** The place of an SBOM in a repository. */
    static String staged(String artifact, String version) {
        return file(artifact, version) + "-cyclonedx.json";
    }

    /** The SBOM of the attempt that has become public. */
    static String released(String artifact, String version) {
        return Sample.sbomText(artifact, version, "1.6");
    }

    /** The SBOM of an attempt that was given up. It states the same product and version. */
    static String abandoned(String artifact) {
        return Sample.sbomText(artifact, "1.1.0", "1.5");
    }

    private static String file(String artifact, String version) {
        return "org/example/" + artifact + "/" + version + "/" + artifact + "-" + version;
    }

    /** The first element with this name. In these POMs, it belongs to the project. */
    private static String element(String pom, String name) {
        Matcher element = Pattern.compile("<" + name + ">([^<]+)<").matcher(pom);
        if (!element.find()) {
            throw new IllegalArgumentException("no " + name);
        }
        return element.group(1);
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
