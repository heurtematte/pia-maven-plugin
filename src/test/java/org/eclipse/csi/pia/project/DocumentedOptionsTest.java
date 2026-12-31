package org.eclipse.csi.pia.project;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.maven.plugin.descriptor.MojoDescriptor;
import org.apache.maven.plugin.descriptor.Parameter;
import org.junit.jupiter.api.Test;

/** Compares {@code docs/options.md} with the descriptor of the plugin (research.md, R31; FR-033). */
class DocumentedOptionsTest {
    private static final Path PAGE = Path.of("docs/options.md");

    /** The first cell of a table, with or without a link. */
    private static final Pattern NAME = Pattern.compile("\\[?`(\\w+)`(?:]\\(#[\\w-]+\\))?");

    /** The rows of the two tables at the beginning of the page, by the name in their first cell. */
    private static Map<String, List<String>> rows(String text) {
        Map<String, List<String>> rows = new TreeMap<>();
        text.substring(0, text.indexOf("\n## Rules"))
                .lines()
                .filter(line -> line.startsWith("|"))
                .map(line -> Arrays.stream(line.split("\\|"))
                        .map(String::strip)
                        .filter(cell -> !cell.isEmpty())
                        .toList())
                .forEach(cells -> {
                    Matcher name = NAME.matcher(cells.get(0));
                    if (name.matches()) {
                        rows.put(name.group(1), cells);
                    }
                });
        return rows;
    }

    @Test
    void theTablesContainEveryOptionAndVariable() throws Exception {
        Map<String, String> expected = new TreeMap<>();
        for (MojoDescriptor goal : DescriptorTest.descriptor().getMojos()) {
            if (goal.getGoal().equals("help")) {
                continue;
            }
            for (Parameter option : DescriptorTest.options(goal)) {
                String property = DescriptorTest.propertyOf(option);
                expected.put(
                        option.getName(),
                        (property.isEmpty() ? "only in a POM" : "`-D" + property + "`")
                                + ", "
                                + (option.getDefaultValue() == null ? "none" : "`" + option.getDefaultValue() + "`"));
            }
        }
        DescriptorTest.environmentVariables().forEach(variable -> expected.put(variable, "variable"));

        Map<String, String> documented = new TreeMap<>();
        rows(Files.readString(PAGE))
                .forEach((name, cells) -> documented.put(
                        name,
                        cells.size() == 2
                                ? "variable"
                                : cells.get(1) + ", " + cells.get(2).replaceFirst("[.,].*", "")));

        assertEquals(expected, documented);
    }

    /** Each option has a section with an example. */
    @Test
    void everyOptionHasASectionWithAnExample() throws Exception {
        String text = Files.readString(PAGE);
        List<String> without = new ArrayList<>();
        for (MojoDescriptor goal : DescriptorTest.descriptor().getMojos()) {
            if (goal.getGoal().equals("help")) {
                continue;
            }
            for (Parameter option : DescriptorTest.options(goal)) {
                boolean found = Arrays.stream(text.split("\n(?=##)"))
                        .filter(section ->
                                section.lines().findFirst().orElse("").contains("`" + option.getName() + "`"))
                        .anyMatch(section -> section.matches(
                                "(?s).*```\\w+\n[^`]*\\b(?:pia\\.)?" + option.getName() + "\\b[^`]*```.*"));
                if (!found) {
                    without.add(option.getName());
                }
            }
        }

        assertEquals(List.of(), without);
        assertFalse(rows(text).isEmpty());
    }
}
