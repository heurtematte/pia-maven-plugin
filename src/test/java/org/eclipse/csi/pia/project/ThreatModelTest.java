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
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * {@code docs/threat-model.md} names a test for each threat. A test that somebody renames or removes would leave a
 * protection there that nobody proves any more. Whether a test proves enough is for the reviewer of a change.
 */
class ThreatModelTest {
    private static final Path PAGE = Path.of("docs/threat-model.md");

    private static final Pattern THREAT = Pattern.compile("\\| \\*\\*(TM-\\d{2})\\*\\* .*");
    private static final Pattern NUMBER = Pattern.compile("TM-\\d{2}( to TM-\\d{2})?");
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
            no test                      | `S205NoToken`, `S204RefusedIdentity` | By hand           | TM-08: it names no test
            nothing about the rest       | Nothing known                        | ''                | TM-03: a column is empty
            a number twice               | **TM-07**                            | **TM-06**         | the numbers are not in order
            an unknown threat            | (TM-10, TM-11)                       | (TM-10, TM-91)    | the diagram names the unknown threat TM-91
            """)
    void noticesTheMistake(String mistake, String right, String wrong, String problem) throws IOException {
        String page = Files.readString(PAGE);
        int place = page.indexOf(right);
        assertNotEquals(-1, place, "the page does not contain: " + right);

        List<String> problems = problems(page.substring(0, place) + wrong + page.substring(place + right.length()));

        assertEquals(problem, problems.isEmpty() ? "" : problems.get(0));
    }

    private static List<String> problems(String page) throws IOException {
        List<String> problems = new ArrayList<>();
        Set<String> tests = tests();
        List<String> numbers = new ArrayList<>();
        for (String line : page.lines().toList()) {
            var threat = THREAT.matcher(line);
            if (!threat.matches()) {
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
        String diagram = page.substring(page.indexOf("```mermaid"), page.lastIndexOf("```"));
        NUMBER.matcher(diagram)
                .results()
                .flatMap(range -> Stream.of(range.group().split(" to ")))
                .filter(number -> !numbers.contains(number))
                .forEach(number -> problems.add("the diagram names the unknown threat " + number));
        return problems;
    }

    /** The classes with tests, the checks of the sample builds and the cases of the release. */
    private static Set<String> tests() throws IOException {
        try (Stream<Path> classes = Files.walk(Path.of("src/test/java"));
                Stream<Path> cases = Files.list(Path.of(".github/release/tests/cases"))) {
            return Stream.concat(
                            classes.filter(file -> file.toString().endsWith("Test.java")
                                    || file.getParent().endsWith("samples")
                                            && !Files.isDirectory(file)
                                            && !file.toString().endsWith("Sample.java")),
                            cases)
                    .map(file -> file.getFileName().toString().replaceFirst("\\.\\w+$", ""))
                    .collect(Collectors.toSet());
        }
    }
}
