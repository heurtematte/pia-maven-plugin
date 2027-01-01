package org.eclipse.csi.pia.project;

import static org.eclipse.csi.pia.project.Yaml.list;
import static org.eclipse.csi.pia.project.Yaml.map;
import static org.eclipse.csi.pia.project.Yaml.value;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * 002, FR-002 to FR-005: several jobs of {@code ci.yml} share the sample builds and the cases of the release. Together
 * they run all of them. Without this test, nobody would notice a new sample that belongs to no job.
 */
class PartsOfTheChecksTest {
    private String checks;
    private List<String> samples;
    private List<String> cases;

    @BeforeEach
    void read() throws IOException {
        checks = Files.readString(Path.of(".github/workflows/ci.yml"));
        samples = names("src/it").stream()
                .filter(name -> Files.isDirectory(Path.of("src/it", name)))
                .toList();
        cases = names(".github/release/tests/cases").stream()
                .map(name -> name.replaceFirst("\\.sh$", ""))
                .toList();
    }

    @Test
    void togetherTheJobsRunEverythingOnce() {
        assertTrue(samples.size() > 100 && cases.size() > 30);
        assertEquals(List.of(), problems(checks, samples, cases));
    }

    @ParameterizedTest
    @CsvSource(textBlock = """
            new-sample, new-sample runs in 0 parts
            0-sample,
            edge-sample,
            s9-01-sample,
            """)
    void noticesANewSampleThatBelongsToNoPart(String sample, String problem) {
        List<String> more = Stream.concat(samples.stream(), Stream.of(sample)).toList();

        assertEquals(problem == null ? List.of() : List.of(problem), problems(checks, more, cases));
    }

    @Test
    void noticesANewCaseThatBelongsToNoPart() {
        List<String> more = Stream.concat(cases.stream(), Stream.of("new-case")).toList();

        assertEquals(List.of("new-case runs in 0 parts"), problems(checks, samples, more));
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', textBlock = """
            'samples: "setup-*,' | 'samples: "'               | setup-parent does not run in every part
            'samples: "s*"'      | 'samples: "s*,0*"'         | 001-fc-12-parent-changes-the-address runs in 2 parts
            'samples: "s*"'      | 'samples: "!edge-*"'       | the samples have an unknown form
            unit-tests: true     | unit-tests: false          | the unit tests do not run in exactly one part
            unit-tests: false    | unit-tests: true           | the unit tests do not run in exactly one part
            'cases: [edge s8,'   | 'cases: [edge,' | s8-01-complete-release runs in 0 parts
            'cases: [edge s8,'   | 'cases: [edge s8 fc-05,' | fc-05-not-merged runs in 2 parts
            '        part:\n'    | '        exclude: [a]\n        part:\n' | the matrix leaves something out
            '- number: 2\n'      | '- number: 1\n'            | the parts are not numbered
            'LEAVE_OUT: ${{ !matrix.part.unit-tests }}' | 'LEAVE_OUT: true' | the step does not run what its part names
            'SAMPLES: ${{ matrix.part.samples }}' | 'SAMPLES: edge-*' | the step does not run what its part names
            '"-DskipTests=$LEAVE_OUT"' | -DskipTests              | the step does not run what its part names
            '"-Dspotbugs.skip=$LEAVE_OUT"' | -Dspotbugs.skip      | the step does not run what its part names
            '"-Dinvoker.test=$SAMPLES"' | -Dinvoker.skip          | the step does not run what its part names
            '        env:\n          SAMPLES' | '        if: false\n        env:\n          SAMPLES' | the step does not run what its part names
            """)
    void noticesWhatNoJobRuns(String right, String wrong, String problem) {
        List<String> problems = problems(WorkflowRulesTest.harm(checks, right, wrong), samples, cases);

        assertTrue(problems.contains(problem), problems.toString());
    }

    /** What the jobs leave out or run twice. */
    private static List<String> problems(String text, List<String> samples, List<String> cases) {
        List<String> problems = new ArrayList<>();
        Map<String, Object> jobs = map(Yaml.parse(text), "jobs");

        Map<String, Object> builds = map(map(jobs.get("verify"), "strategy"), "matrix");
        List<?> parts = list(builds, "part");
        if (!builds.keySet().equals(Set.of("version", "part"))) {
            problems.add("the matrix leaves something out");
        }
        if (!parts.stream().map(part -> value(part, "number")).toList().equals(List.of("1", "2"))) {
            problems.add("the parts are not numbered");
        }
        if (!parts.stream()
                .map(part -> value(part, "unit-tests"))
                .sorted()
                .toList()
                .equals(List.of("false", "true"))) {
            problems.add("the unit tests do not run in exactly one part");
        }
        // The values above have an effect only if this step uses them.
        if (list(jobs.get("verify"), "steps").stream().noneMatch(PartsOfTheChecksTest::runsItsPart)) {
            problems.add("the step does not run what its part names");
        }
        List<List<String>> patterns = parts.stream()
                .map(part -> List.of(value(part, "samples").toString().split(",")))
                .toList();
        if (patterns.stream().flatMap(List::stream).anyMatch(pattern -> !pattern.matches("[a-z0-9-]+\\*"))) {
            problems.add("the samples have an unknown form");
            return problems;
        }
        for (String sample : samples) {
            long count = patterns.stream()
                    .filter(part -> part.stream().anyMatch(pattern -> matches(pattern, sample)))
                    .count();
            if (sample.startsWith("setup-")) {
                if (count != parts.size()) {
                    problems.add(sample + " does not run in every part");
                }
            } else if (count != 1) {
                problems.add(sample + " runs in " + count + " parts");
            }
        }

        List<?> releases = list(map(map(jobs.get("release"), "strategy"), "matrix"), "cases");
        for (String name : cases) {
            long count = releases.stream()
                    .filter(part -> Arrays.stream(part.toString().split(" ")).anyMatch(name::startsWith))
                    .count();
            if (count != 1) {
                problems.add(name + " runs in " + count + " parts");
            }
        }
        return problems;
    }

    /** SEC-051: the step has exactly these entries, and therefore no condition either. */
    private static boolean runsItsPart(Object step) {
        return step instanceof Map<?, ?> entries
                && entries.keySet().equals(Set.of("name", "env", "run"))
                && map(step, "env")
                        .equals(Map.of(
                                "SAMPLES", "${{ matrix.part.samples }}",
                                "LEAVE_OUT", "${{ !matrix.part.unit-tests }}"))
                && value(step, "run").toString().strip().equals("""
                        mvn --batch-mode --show-version verify \\
                          "-Dinvoker.test=$SAMPLES" "-DskipTests=$LEAVE_OUT" "-Dspotbugs.skip=$LEAVE_OUT\"""");
    }

    /** As the Invoker Plugin reads a pattern. */
    private static boolean matches(String pattern, String name) {
        return FileSystems.getDefault().getPathMatcher("glob:" + pattern).matches(Path.of(name));
    }

    private static List<String> names(String folder) throws IOException {
        try (Stream<Path> files = Files.list(Path.of(folder))) {
            return files.map(file -> file.getFileName().toString()).sorted().toList();
        }
    }
}
