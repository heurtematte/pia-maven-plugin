package org.eclipse.csi.pia.project;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * {@code docs/threat-model.md} names a test for each threat. A test that somebody renames or removes would leave a
 * protection there that nobody proves any more. A threat without a row, or with one that this class cannot read, would
 * disappear without a word. Whether a test proves enough is for the reviewer of a change.
 */
class ThreatModelTest {
    private static final Path PAGE = Path.of("docs/threat-model.md");

    /** The highest number that a threat has ever had. A new threat raises it. */
    private static final int LAST = 27;

    /** The numbers of removed threats, such as {@code TM-05}. Nobody uses them again. */
    private static final Set<String> REMOVED = Set.of();

    private static final List<String> HEAD =
            List.of("| Threat | Protection | Proof | What is left |", "| --- | --- | --- | --- |");

    private static final Pattern THREAT = Pattern.compile("\\| \\*\\*(TM-\\d{2})\\*\\* .*");
    private static final Pattern NUMBER = Pattern.compile("TM-(\\d{2})(?: to TM-(\\d{2}))?");
    private static final Pattern NAME = Pattern.compile("`([^`]+)`");

    @Test
    void everyThreatHasATestThatExists() throws IOException {
        assertEquals(List.of(), problems(Files.readString(PAGE)));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', textBlock = """
            a class that does not exist  | `TokenCheckTest`                     | `TokenChecksTest` | TM-05: there is no test TokenChecksTest
            a case that does not exist   | `fc-07-moved-tag`                    | `fc-07-tag`       | TM-22: there is no test fc-07-tag
            a class that tests nothing   | `HostNameCheckTest`                  | `Yaml`            | TM-04: there is no test Yaml
            a sample without a folder    | `S405Redirect`                       | `SetupParent`     | TM-03: there is no test SetupParent
            no test                      | `S205NoToken`, `S204RefusedIdentity` | By hand           | TM-08: it names no test
            nothing about the rest       | Nothing known                        | ''                | TM-03: a column is empty
            a number twice               | **TM-07**                            | **TM-06**         | the numbers are not in order
            an unknown threat            | (TM-10, TM-11)                       | (TM-10, TM-91)    | the diagram names the unknown threat TM-91
            an unknown threat in a range | TM-04 to TM-08                       | TM-26 to TM-29    | the diagram names the unknown threat TM-28
            """)
    void noticesTheMistake(String mistake, String right, String wrong, String problem) throws IOException {
        String page = Files.readString(PAGE);
        int place = page.indexOf(right);
        assertNotEquals(-1, place, "the page does not contain: " + right);

        List<String> problems = problems(page.substring(0, place) + wrong + page.substring(place + right.length()));

        assertEquals(problem, problems.isEmpty() ? "" : problems.get(0));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = ';', textBlock = """
            no test             ; | **TM-28** Threat | None | By hand | All |   ; TM-28: it names no test
            not bold            ; | TM-28 Threat | None | By hand | All |       ; this row does not begin with a number such as **TM-01**: | TM-28 Threat
            no number           ; | **Threat** | None | By hand | All |         ; this row does not begin with a number such as **TM-01**: | **Threat**
            a second blank      ; |  **TM-28** Threat | None | By hand | All |  ; this row does not begin with a number such as **TM-01**: |  **TM-28** Threat
            a colon             ; | **TM-28**: Threat | None | By hand | All |  ; this row does not begin with a number such as **TM-01**: | **TM-28**: Threat
            no line in front    ; **TM-28** Threat | None | By hand | All       ; this row does not begin with a number such as **TM-01**: **TM-28** Threat
            a number too high   ; | **TM-28** Threat | None | `TextTest` | All | ; TM-28: raise the last number in this test
            """)
    void noticesTheNewRow(String mistake, String row, String problem) throws IOException {
        String page = Files.readString(PAGE);
        int end = page.indexOf("\n", page.indexOf("| **TM-27** ")) + 1;

        List<String> problems = problems(page.substring(0, end) + row + "\n" + page.substring(end));

        assertEquals(List.of(problem), problems.stream().limit(1).toList());
    }

    /** The first one, one that the diagram names only inside a range, and the last one. */
    @ParameterizedTest
    @ValueSource(strings = {"TM-01", "TM-15", "TM-27"})
    void noticesAMissingRow(String number) throws IOException {
        String page = Files.readString(PAGE).replaceFirst("(?m)^\\| \\*\\*" + number + "\\*\\* .*\\R", "");

        assertEquals(
                number + ": it has no row", problems(page).stream().findFirst().orElse(""));
    }

    private static List<String> problems(String page) throws IOException {
        List<String> problems = new ArrayList<>();
        Set<String> tests = tests();
        List<String> numbers = new ArrayList<>();
        for (String line : rows(page)) {
            var threat = THREAT.matcher(line);
            if (!threat.matches()) {
                problems.add("this row does not begin with a number such as **TM-01**: "
                        + line.replaceFirst("(?<=.)\\s*\\|.*", ""));
                continue;
            }
            String number = threat.group(1);
            numbers.add(number);
            List<String> columns =
                    Stream.of(line.substring(1).split("\\|")).map(String::strip).toList();
            if (columns.size() != 4 || columns.contains("")) {
                problems.add(number + ": a column is empty");
                continue;
            }
            List<String> names = NAME.matcher(columns.get(2))
                    .results()
                    .map(name -> name.group(1))
                    .toList();
            if (names.isEmpty()) {
                problems.add(number + ": it names no test");
            }
            names.stream()
                    .filter(name -> !tests.contains(name))
                    .forEach(name -> problems.add(number + ": there is no test " + name));
        }
        if (numbers.isEmpty() || !numbers.equals(List.copyOf(new TreeSet<>(numbers)))) {
            problems.add("the numbers are not in order");
        }
        List<String> expected =
                numbers(1, LAST).filter(number -> !REMOVED.contains(number)).toList();
        expected.stream()
                .filter(number -> !numbers.contains(number))
                .forEach(number -> problems.add(number + ": it has no row"));
        numbers.stream()
                .filter(number -> !expected.contains(number))
                .forEach(number -> problems.add(number
                        + (REMOVED.contains(number) ? ": it was removed" : ": raise the last number in this test")));
        String diagram = page.substring(page.indexOf("```mermaid"), page.lastIndexOf("```"));
        NUMBER.matcher(diagram)
                .results()
                .flatMap(range -> numbers(
                        Integer.parseInt(range.group(1)),
                        Integer.parseInt(range.group(2) == null ? range.group(1) : range.group(2))))
                .filter(number -> !numbers.contains(number))
                .forEach(number -> problems.add("the diagram names the unknown threat " + number));
        return problems;
    }

    /** All lines of the tables under "Threats" except their heads, whatever they look like. */
    private static List<String> rows(String page) {
        int start = page.indexOf("\n## Threats\n") + 1;
        return page.substring(start, page.indexOf("\n## ", start))
                .lines()
                .filter(line -> line.contains("|") && !HEAD.contains(line))
                .toList();
    }

    private static Stream<String> numbers(int first, int last) {
        return IntStream.rangeClosed(first, last).mapToObj("TM-%02d"::formatted);
    }

    /**
     * The classes with tests, the checks of the sample builds and the cases of the release. Without its folder, the class
     * of a sample never runs. {@link SampleFoldersTest} makes sure that each folder has its class.
     */
    private static Set<String> tests() throws IOException {
        try (Stream<Path> classes = Files.walk(Path.of("src/test/java"));
                Stream<Path> samples = Files.list(Path.of("src/it"));
                Stream<Path> cases = Files.list(Path.of(".github/release/tests/cases"))) {
            Stream<String> files = Stream.concat(
                            classes.filter(file -> file.toString().endsWith("Test.java")), cases)
                    .map(file -> file.getFileName().toString().replaceFirst("\\.\\w+$", ""));
            Stream<String> builds = samples.filter(Files::isDirectory)
                    .map(folder -> folder.getFileName().toString())
                    .filter(name -> !name.startsWith("setup-"))
                    .map(SampleFoldersTest::className);
            return Stream.concat(files, builds).collect(Collectors.toSet());
        }
    }
}
