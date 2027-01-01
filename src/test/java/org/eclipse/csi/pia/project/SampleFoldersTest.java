package org.eclipse.csi.pia.project;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.eclipse.csi.pia.samples.Sample;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The Invoker Plugin passes over a hook with a wrong name and every build after a gap in the numbers without a word. This
 * test finds such mistakes in {@code src/it/}: research.md, R25.
 */
class SampleFoldersTest {
    private static final Path SAMPLES = Path.of("src/it");
    private static final Pattern NUMBERED = Pattern.compile("(?:invoker\\..+|prebuild|verify)\\.(\\d+)(?:\\.groovy)?");

    /** A plugin, a dependency or an extension with its version, in any POM or in {@code .mvn/extensions.xml}. */
    private static final List<String> DECLARATIONS = List.of("plugin", "dependency", "extension");

    @TempDir
    private Path folder;

    @Test
    void allFoldersAreComplete() throws IOException {
        List<String> problems = new ArrayList<>();
        List<Path> samples = folders();
        for (Path sample : samples) {
            problems.addAll(problems(sample));
        }

        assertFalse(samples.isEmpty());
        assertEquals(List.of(), problems);
    }

    /** Folders whose name begins with {@code setup-} prepare something for the others. They need no class like the others. */
    private static List<Path> folders() throws IOException {
        try (Stream<Path> folders = Files.list(SAMPLES)) {
            return folders.filter(Files::isDirectory)
                    .filter(path -> !path.getFileName().toString().startsWith("setup-"))
                    .sorted()
                    .toList();
        }
    }

    @Test
    void noVersionStandsOnlyInASample() throws IOException {
        List<String> problems = new ArrayList<>();
        try (Stream<Path> files = Files.walk(SAMPLES)) {
            for (Path file :
                    files.filter(path -> path.toString().endsWith(".xml")).toList()) {
                fixedVersions(Files.readString(file)).forEach(version -> problems.add(file + ": " + version));
            }
        }

        assertEquals(List.of(), problems);
    }

    /** What the name of a folder says about the name of its class, such as {@code S101DirectCall}. */
    static String className(String folder) {
        StringBuilder name = new StringBuilder(Character.isDigit(folder.charAt(0)) ? "Spec" : "");
        for (String part : folder.split("-")) {
            name.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return name.toString();
    }

    private static List<String> problems(Path folder) throws IOException {
        List<String> problems = new ArrayList<>();
        String name = folder.getFileName().toString();
        Properties properties = new Properties();
        if (Files.exists(folder.resolve("invoker.properties"))) {
            try (Reader file = Files.newBufferedReader(folder.resolve("invoker.properties"))) {
                properties.load(file);
            }
        }
        List<String> names = new ArrayList<>(properties.stringPropertyNames());
        try (Stream<Path> files = Files.list(folder)) {
            files.map(file -> file.getFileName().toString())
                    .filter(file -> file.endsWith(".groovy"))
                    .forEach(names::add);
        }
        TreeSet<Integer> builds = new TreeSet<>(List.of(1));
        for (String each : new TreeSet<>(names)) {
            Matcher numbered = NUMBERED.matcher(each);
            if (numbered.matches()) {
                builds.add(Integer.valueOf(numbered.group(1)));
            } else {
                problems.add(name + ": " + each + " belongs to no build");
            }
        }
        for (int build = 1; build <= builds.last(); build++) {
            if (!properties.containsKey("invoker.goals." + build)) {
                problems.add(name + ": invoker.goals." + build + " is missing");
            }
            checkHook(problems, folder, "prebuild." + build + ".groovy", "before(" + build);
            checkHook(problems, folder, "verify." + build + ".groovy", "after(" + build);
        }
        try {
            Class<?> hooks = Class.forName(Sample.class.getPackageName() + "." + className(name));
            if (!Sample.class.isAssignableFrom(hooks)) {
                problems.add(name + ": " + hooks.getName() + " does not extend Sample");
            }
        } catch (ClassNotFoundException e) {
            problems.add(name + ": the class " + className(name) + " is missing");
        }
        // The Invoker Plugin writes the settings files of all samples into the same folder.
        properties.forEach((key, value) -> {
            if (key.toString().startsWith("invoker.settingsFile")
                    && !value.toString().endsWith("/" + name + "/" + name + ".xml")) {
                problems.add(name + ": " + key + " does not name " + name + ".xml in the folder of the sample");
            }
        });
        return problems;
    }

    private static void checkHook(List<String> problems, Path folder, String file, String call) throws IOException {
        String name = folder.getFileName().toString();
        String expected =
                "new " + Sample.class.getPackageName() + "." + className(name) + "()." + call + ", binding.variables)";
        Path hook = folder.resolve(file);
        if (!Files.exists(hook)) {
            problems.add(name + ": " + file + " is missing");
        } else if (!Files.readString(hook).strip().equals(expected)) {
            problems.add(name + ": " + file + " is not the line " + expected);
        }
    }

    /** Dependabot reads only the main POM. A version that stands only in a sample would never be updated. */
    private static List<String> fixedVersions(String xml) {
        List<String> found = new ArrayList<>();
        for (String kind : DECLARATIONS) {
            Matcher declaration = Pattern.compile("<" + kind + ">(.*?)</" + kind + ">", Pattern.DOTALL)
                    .matcher(xml);
            while (declaration.find()) {
                String group = element(declaration.group(1), "groupId");
                String version = element(declaration.group(1), "version");
                if (!group.startsWith("org.example") && !version.matches("|@[a-z.-]+@|\\$\\{[^}]+\\}")) {
                    found.add(element(declaration.group(1), "artifactId") + " " + version);
                }
            }
        }
        Matcher property = Pattern.compile("<([\\w.-]*version[\\w.-]*)>([^<]+)</\\1>")
                .matcher(xml.replaceAll("(?s)^(?!.*<properties>).*|^.*?<properties>|</properties>.*$", ""));
        while (property.find()) {
            if (!property.group(2).matches("@[a-z.-]+@")) {
                found.add(property.group(1) + " " + property.group(2));
            }
        }
        return found;
    }

    private static String element(String xml, String name) {
        Matcher element =
                Pattern.compile("<" + name + ">([^<]*)</" + name + ">").matcher(xml);
        return element.find() ? element.group(1).strip() : "";
    }

    /** The rest of this class shows that the rules above find each mistake. */
    @BeforeEach
    void createACompleteSample() throws IOException {
        folder = Files.createDirectory(folder.resolve("edge-help"));
        write("invoker.properties", "invoker.goals.1 = a\ninvoker.goals.2 = b\ninvoker.buildResult.2 = failure\n");
        for (int build = 1; build <= 2; build++) {
            write("prebuild." + build + ".groovy", hook("before", build));
            write("verify." + build + ".groovy", hook("after", build));
        }
    }

    private static String hook(String method, int build) {
        return "new org.eclipse.csi.pia.samples.EdgeHelp()." + method + "(" + build + ", binding.variables)\n";
    }

    private void write(String file, String content) throws IOException {
        Files.writeString(folder.resolve(file), content);
    }

    @Test
    void acceptsACompleteSample() throws IOException {
        assertEquals(List.of(), problems(folder));
    }

    @Test
    void noticesAMissingHook() throws IOException {
        Files.delete(folder.resolve("prebuild.1.groovy"));
        Files.delete(folder.resolve("verify.2.groovy"));

        assertEquals(
                List.of("edge-help: prebuild.1.groovy is missing", "edge-help: verify.2.groovy is missing"),
                problems(folder));
    }

    @Test
    void noticesAGapInTheNumbers() throws IOException {
        write("invoker.properties", "invoker.goals.1 = a\ninvoker.goals.3 = c\n");
        write("prebuild.3.groovy", hook("before", 3));
        write("verify.3.groovy", hook("after", 3));

        assertEquals(List.of("edge-help: invoker.goals.2 is missing"), problems(folder));
    }

    @Test
    void noticesAnythingWithoutANumber() throws IOException {
        write("invoker.properties", "invoker.goals = a\ninvoker.goals.1 = a\ninvoker.goals.2 = b\n");
        write("postbuild.groovy", "true");

        assertEquals(
                List.of(
                        "edge-help: invoker.goals belongs to no build",
                        "edge-help: postbuild.groovy belongs to no build"),
                problems(folder));
    }

    @Test
    void noticesAHookThatDoesSomethingElse() throws IOException {
        write("verify.1.groovy", hook("after", 2));

        assertEquals(
                List.of("edge-help: verify.1.groovy is not the line "
                        + hook("after", 1).strip()),
                problems(folder));
    }

    @Test
    void noticesASampleWithoutAClass() throws IOException {
        Path other = Files.createDirectory(folder.resolveSibling("001-fc-99-absent"));
        Files.writeString(other.resolve("invoker.properties"), "invoker.goals.1 = a\n");
        String hook = "new org.eclipse.csi.pia.samples.Spec001Fc99Absent().";
        Files.writeString(other.resolve("prebuild.1.groovy"), hook + "before(1, binding.variables)");
        Files.writeString(other.resolve("verify.1.groovy"), hook + "after(1, binding.variables)");

        assertEquals(List.of("001-fc-99-absent: the class Spec001Fc99Absent is missing"), problems(other));
    }

    @Test
    void noticesASettingsFileThatAnotherSampleCouldReplace() throws IOException {
        String goals = "invoker.goals.1 = a\ninvoker.goals.2 = b\ninvoker.settingsFile.";
        write("invoker.properties", goals + "1 = /x/edge-help/edge-help.xml\n");
        assertEquals(List.of(), problems(folder));

        write("invoker.properties", goals + "2 = /x/edge-help/settings.xml\n");
        assertEquals(
                List.of("edge-help: invoker.settingsFile.2 does not name edge-help.xml in the folder of the sample"),
                problems(folder));
    }

    @Test
    void noticesAVersionThatStandsOnlyInASample() {
        String ours = "<groupId>org.eclipse.csi</groupId><artifactId>pia-maven-plugin</artifactId>";

        assertEquals(List.of(), fixedVersions("<plugin>" + ours + "<version>@project.version@</version></plugin>"));
        assertEquals(List.of(), fixedVersions("<plugin>" + ours + "</plugin>"));
        assertEquals(
                List.of(),
                fixedVersions("<project><version>1.1.0</version><dependency><groupId>org.example.a</groupId>"
                        + "<artifactId>b</artifactId><version>1</version></dependency></project>"));
        assertEquals(
                List.of("pia-maven-plugin 1.0.0"),
                fixedVersions("<plugin>" + ours + "<configuration/><version>1.0.0</version></plugin>"));
        assertEquals(
                List.of("a 2"),
                fixedVersions("<plugin>" + ours + "<version>@project.version@</version><dependencies><dependency>"
                        + "<artifactId>a</artifactId><version>2</version></dependency></dependencies></plugin>"));
        assertEquals(
                List.of("maven-jar-plugin 3.5.1"),
                fixedVersions("<extension>\n  <artifactId>maven-jar-plugin</artifactId>\n  <version>3.5.1</version>\n"
                        + "</extension>"));
        assertEquals(
                List.of("version.jar 3.5.1"),
                fixedVersions("<version>1</version><properties><version.jar>3.5.1</version.jar>"
                        + "<version.a>@version.a@</version.a></properties><version>2</version>"));
    }
}
