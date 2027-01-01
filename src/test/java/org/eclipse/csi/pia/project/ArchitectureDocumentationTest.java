package org.eclipse.csi.pia.project;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * FR-044 and SC-012: {@code docs/architecture.md} contains six diagrams of the C4 model, and each one can be understood
 * on its own. The test reads the source of the diagrams. Whether they are right is for the reviewer of a change.
 */
class ArchitectureDocumentationTest {
    private static final Path PAGE = Path.of("docs/architecture.md");

    /** The kinds of diagrams with the elements that FR-044 asks for, in the order of the page. */
    private static final List<Map.Entry<String, List<String>>> DIAGRAMS = List.of(
            Map.entry(
                    "System context diagram",
                    List.of(
                            "Maintainer",
                            "PIA administrator",
                            "CI platform",
                            "Maven build",
                            "PIA installation",
                            "SBOM service")),
            Map.entry(
                    "Container diagram",
                    List.of(
                            "POM",
                            "Parent POM",
                            "SBOM producer",
                            "SBOM files",
                            "pia-maven-plugin",
                            "PIA installation")),
            Map.entry("Component diagram", List.copyOf(new TreeSet<>(PackageRulesTest.MAY_USE.keySet()))),
            Map.entry(
                    "Dynamic diagram",
                    List.of("Maven", "pia-maven-plugin", "SBOM files", "CI platform", "PIA installation")),
            Map.entry(
                    "Deployment diagram",
                    List.of("Build of the project", "Stored SBOM files", "Token service", "pia-maven-plugin")),
            Map.entry(
                    "Deployment diagram",
                    List.of("Other code of the build", "SBOM files", "Token service", "pia-maven-plugin")));

    private static final Pattern BLOCK = Pattern.compile("(?ms)^```mermaid\\n(.*?)^```\\n\\n?(.*?)(?=\\n\\n|\\z)");
    private static final Pattern TITLE = Pattern.compile("(?m)\\A---\\ntitle: \"?([^\"\\n]+?)\"?\\n");

    /** A name, a type in brackets and a task. A sequence diagram knows no bold text. */
    private static final Pattern LABEL =
            Pattern.compile("(<b>)?(?<name>[^<]+)(</b>)?<br/>\\[(?<type>[^\\]]+)]<br/>(<br/>)?(?<task>[^<\\s].*)");

    private static final Pattern NODE = Pattern.compile("^ +(\\w+)[\\[(]+\"(.*)\"[\\])]+$");
    private static final Pattern FRAME = Pattern.compile("^ +subgraph (\\w+) \\[\"(.*)\"]$");
    private static final Pattern ARROW = Pattern.compile("^ +(\\w+) (-->|-\\.->)(?:\\|\"(.*)\"\\|)? (\\w+)$");
    private static final Pattern CLASS = Pattern.compile("^ +class ([\\w,]+) (\\w+)$");

    private static final Pattern PARTICIPANT = Pattern.compile("^ +participant (\\w+) as (.*)$");
    private static final Pattern MESSAGE = Pattern.compile("^ +(\\w+)-?->>(\\w+):(.*)$");

    /** The colors, and the word in the key that explains each one. */
    private static final Map<String, String> COLORS = Map.of(
            "person", "Dark blue",
            "project", "Blue",
            "plugin", "Orange",
            "unit", "Light orange",
            "external", "Gray");

    /** One arrow of a diagram. */
    private record Arrow(String from, String to, String text) {}

    /** What the source of a diagram says. {@code frames} names the innermost frame around each element. */
    private record Diagram(
            Map<String, String> names, Map<String, String> frames, List<Arrow> arrows, List<String> problems) {}

    @Test
    void thePageContainsTheSixDiagrams() throws IOException {
        assertEquals(List.of(), problems(Files.readString(PAGE)));
    }

    /** Each of these mistakes makes a diagram hard to understand on its own. */
    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', textBlock = """
            no title             | (?m)^title: .*\\n                                    | ''              | Diagram 1: the title does not begin with System context diagram
            another kind         | title: "?Container diagram                           | title: Overview | Diagram 2: the title does not begin with Container diagram
            a diagram less       | (?s)```mermaid.*?```                                 | ''              | only 5 diagrams
            no key               | \\*\\*Key\\*\\*:                                     | Remark:         | Diagram 1: no key
            a color without key  | Orange: the plugin                                   | The plugin      | Diagram 2: the key does not explain the color of plugin
            an element, no type  | <br/>\\[Person]                                      | ''              | Diagram 1: the element maintainer does not show
            an element, no task  | (<b>PIA administrator</b><br/>\\[Person])[^"]*       | $1              | Diagram 1: the element admin does not show
            an arrow, no text    | -->\\S"[^"]+"\\S                                     | -->             | Diagram 1: the arrow from maintainer to ci has no text
            an arrow to nothing  | (?m)\\bpia$                                          |  nobody         | Diagram 1: an arrow leads to the unknown element nobody
            a frame without type |  \\[System]"]                                        | "]              | Diagram 2: the frame build has no type
            a message, no text   | (->>plugin:).*                                       | $1              | Diagram 4: the arrow from maven to plugin has no text
            a unit less          | <b>transport</b>                                     | <b>network</b>  | Diagram 3: the element transport is missing
            an element less      | <b>Parent POM</b>                                    | <b>Settings</b> | Diagram 2: the element Parent POM is missing
            no color             | (?m)^ +class .*\\n                                   | ''              | Diagram 1: the elements with a color are
            """)
    void noticesTheMistake(String mistake, Pattern right, String wrong, String problem) throws IOException {
        String page = Files.readString(PAGE);
        String changed = right.matcher(page).replaceFirst(wrong);
        List<String> problems = problems(changed);

        assertFalse(changed.equals(page), "the page does not contain " + right);
        assertTrue(
                problems.stream().anyMatch(found -> found.startsWith(problem)), mistake + " leads only to " + problems);
    }

    /** The arrows between the units stay within the rules for the packages. */
    @Test
    void theComponentDiagramAgreesWithTheCode() throws IOException {
        Diagram components = diagrams(Files.readString(PAGE)).get(2);
        List<String> wrong = new ArrayList<>();
        int between = 0;
        for (Arrow arrow : components.arrows()) {
            String from = components.names().get(arrow.from());
            String to = components.names().get(arrow.to());
            if (PackageRulesTest.MAY_USE.containsKey(from) && PackageRulesTest.MAY_USE.containsKey(to)) {
                between++;
                if (!PackageRulesTest.MAY_USE.get(from).contains(to)) {
                    wrong.add(from + " uses " + to);
                }
            }
        }

        assertEquals(List.of(), wrong);
        assertTrue(between >= 7, "too few arrows between units: " + between);
    }

    /** The table on the page is the one that the test for the packages applies. */
    @Test
    void theTableOfTheUnitsAgreesWithTheCode() throws IOException {
        Map<String, Set<String>> table = Files.readString(PAGE)
                .lines()
                .filter(line -> line.matches("\\| `\\w+` \\|.*"))
                .map(line -> line.split(" *\\| *"))
                .collect(Collectors.toMap(
                        cells -> cells[1].replace("`", ""),
                        cells -> Pattern.compile("`(\\w+)`")
                                .matcher(cells[3])
                                .results()
                                .map(unit -> unit.group(1))
                                .collect(Collectors.toCollection(TreeSet::new)),
                        (one, other) -> one,
                        TreeMap::new));
        Set<String> packages;
        try (Stream<Path> folders = Files.list(Path.of("src/main/java/org/eclipse/csi/pia"))) {
            packages = folders.filter(Files::isDirectory)
                    .map(folder -> folder.getFileName().toString())
                    .collect(Collectors.toSet());
        }

        assertEquals(PackageRulesTest.MAY_USE, table);
        assertEquals(packages, table.keySet());
    }

    /** 001, FR-018 and FR-019: with a job of its own, only this job receives the token. */
    @Test
    void theDeploymentDiagramsShowWhoCanReachTheToken() throws IOException {
        List<Diagram> diagrams = diagrams(Files.readString(PAGE));
        Diagram separate = diagrams.get(4);
        Diagram main = diagrams.get(5);

        assertEquals(Set.of("Publication job [CI job]"), jobsWithTheToken(separate));
        assertEquals("Build job [CI job]", frameOf(separate, "Build of the project"));
        assertEquals(Set.of("Build job [CI job]"), jobsWithTheToken(main));
        assertEquals("Build job [CI job]", frameOf(main, "Other code of the build"));
        assertTrue(
                main.arrows().stream()
                        .anyMatch(arrow -> "Token service".equals(main.names().get(arrow.from()))
                                && "Other code of the build".equals(main.names().get(arrow.to()))),
                "the diagram does not show that other code can reach the token");
    }

    /** FR-044: the new token for each upload, the point up to which nothing has been sent, and a step that fails. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            each project      | a project has failed or was not built
            the checks        | reads and checks every selected SBOM
            all problems      | lists all problems and fails the build
            the dry run       | a dry run
            the border        | Up to here, no token was obtained and nothing was sent
            the loop          | loop each SBOM, one after the other
            the token         | obtains a new token
            no token          | there is no usable token
            the end           | forgets the token
            the first failure | ends with the first SBOM that is not accepted
            """)
    void theDynamicDiagramShows(String topic, String text) throws IOException {
        String source = sources(Files.readString(PAGE)).get(3).replaceAll("<br/>|\\s+", " ");

        assertTrue(source.contains(text), topic);
    }

    /** The diagrams apply to every platform. The page may name one when it explains how to add another. */
    @Test
    void theDiagramsNameNoPlatform() throws IOException {
        for (String source : sources(Files.readString(PAGE))) {
            assertFalse(source.matches("(?is).*(github|gitlab|jenkins).*"), source);
        }
    }

    private static List<String> sources(String page) {
        return BLOCK.matcher(page).results().map(block -> block.group(1)).toList();
    }

    private static List<Diagram> diagrams(String page) {
        return sources(page).stream().map(ArchitectureDocumentationTest::read).toList();
    }

    private static List<String> problems(String page) {
        List<String> problems = new ArrayList<>();
        Matcher block = BLOCK.matcher(page);
        int number = 0;
        while (block.find()) {
            String source = block.group(1);
            String key = block.group(2);
            if (number == DIAGRAMS.size()) {
                problems.add("a diagram too many");
                break;
            }
            String kind = DIAGRAMS.get(number).getKey();
            String name = "Diagram " + (number + 1) + ": ";
            Matcher title = TITLE.matcher(source);
            if (!title.find() || !title.group(1).startsWith(kind + " of ")) {
                problems.add(name + "the title does not begin with " + kind);
            }
            if (!key.startsWith("**Key**: ")) {
                problems.add(name + "no key");
            }
            Diagram diagram = read(source);
            diagram.problems().forEach(problem -> problems.add(name + problem));
            for (String element : DIAGRAMS.get(number).getValue()) {
                if (!diagram.names().containsValue(element)) {
                    problems.add(name + "the element " + element + " is missing");
                }
            }
            source.lines().map(CLASS::matcher).filter(Matcher::matches).forEach(color -> {
                if (!key.replaceAll("\\s+", " ").contains(COLORS.get(color.group(2)) + ":")) {
                    problems.add(name + "the key does not explain the color of " + color.group(2));
                }
            });
            number++;
        }
        if (number < DIAGRAMS.size()) {
            problems.add("only " + number + " diagrams");
        }
        return problems;
    }

    private static Diagram read(String source) {
        return source.contains("\nsequenceDiagram\n") ? sequence(source) : flowchart(source);
    }

    private static Diagram flowchart(String source) {
        Diagram diagram =
                new Diagram(new LinkedHashMap<>(), new LinkedHashMap<>(), new ArrayList<>(), new ArrayList<>());
        List<String> frames = new ArrayList<>();
        Set<String> colored = new TreeSet<>();
        for (String line : source.substring(source.indexOf("\nflowchart ") + 1)
                .lines()
                .skip(1)
                .toList()) {
            Matcher frame = FRAME.matcher(line);
            Matcher node = NODE.matcher(line);
            Matcher arrow = ARROW.matcher(line);
            Matcher color = CLASS.matcher(line);
            if (frame.matches()) {
                frames.add(frame.group(2));
                if (!frame.group(2).matches(".+ \\[.+]")) {
                    diagram.problems().add("the frame " + frame.group(1) + " has no type");
                }
            } else if (line.isBlank() || line.matches(" +(classDef|style) .*")) {
                continue;
            } else if (line.strip().equals("end")) {
                frames.remove(frames.size() - 1);
            } else if (node.matches()) {
                element(diagram, node.group(1), node.group(2));
                diagram.frames().put(node.group(1), frames.isEmpty() ? "" : frames.get(frames.size() - 1));
            } else if (arrow.matches()) {
                arrow(diagram, arrow.group(1), arrow.group(4), arrow.group(3));
            } else if (color.matches()) {
                colored.addAll(List.of(color.group(1).split(",")));
            } else {
                diagram.problems().add("this line is not clear: " + line.strip());
            }
        }
        if (!colored.equals(new TreeSet<>(diagram.names().keySet()))) {
            diagram.problems().add("the elements with a color are " + colored);
        }
        return diagram;
    }

    private static Diagram sequence(String source) {
        Diagram diagram =
                new Diagram(new LinkedHashMap<>(), new LinkedHashMap<>(), new ArrayList<>(), new ArrayList<>());
        for (String line : source.lines().toList()) {
            Matcher participant = PARTICIPANT.matcher(line);
            Matcher message = MESSAGE.matcher(line);
            if (participant.matches()) {
                element(diagram, participant.group(1), participant.group(2));
            } else if (message.matches()) {
                arrow(diagram, message.group(1), message.group(2), message.group(3));
            } else if (line.contains(">>")) {
                diagram.problems().add("this line is not clear: " + line.strip());
            }
        }
        return diagram;
    }

    private static void element(Diagram diagram, String id, String label) {
        Matcher parts = LABEL.matcher(label);
        if (parts.matches()) {
            diagram.names().put(id, parts.group("name"));
        } else {
            diagram.names().put(id, "");
            diagram.problems().add("the element " + id + " does not show its name, its type and its task");
        }
    }

    private static void arrow(Diagram diagram, String from, String to, String text) {
        diagram.arrows().add(new Arrow(from, to, text));
        if (text == null || text.isBlank()) {
            diagram.problems().add("the arrow from " + from + " to " + to + " has no text");
        }
        for (String end : List.of(from, to)) {
            if (!diagram.names().containsKey(end)) {
                diagram.problems().add("an arrow leads to the unknown element " + end);
            }
        }
    }

    private static Set<String> jobsWithTheToken(Diagram diagram) {
        return diagram.arrows().stream()
                .filter(arrow -> "Token service".equals(diagram.names().get(arrow.from())))
                .map(arrow -> diagram.frames().get(arrow.to()))
                .filter(frame -> frame.endsWith("[CI job]"))
                .collect(Collectors.toSet());
    }

    private static String frameOf(Diagram diagram, String name) {
        return diagram.names().entrySet().stream()
                .filter(element -> element.getValue().equals(name))
                .map(element -> diagram.frames().get(element.getKey()))
                .findFirst()
                .orElse("");
    }
}
