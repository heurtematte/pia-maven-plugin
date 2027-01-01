package org.eclipse.csi.pia.project;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The supported versions of Java and Maven stand in three files: 002, FR-005 and SC-003. */
class SupportedVersionsTest {
    private Object checks;
    private List<?> pairs;

    @BeforeEach
    void readTheChecks() throws IOException {
        checks = Yaml.map(Yaml.map(Yaml.parse(read(".github/workflows/ci.yml")), "jobs"), "verify");
        pairs = Yaml.list(Yaml.map(Yaml.map(checks, "strategy"), "matrix"), "version");
    }

    @Test
    void eachCheckUsesTheVersionsInItsName() {
        List<?> steps = Yaml.list(checks, "steps");

        assertEquals(
                "Java ${{ matrix.version.java }}, Maven ${{ matrix.version.maven }}, part ${{ matrix.part.number }}",
                Yaml.value(checks, "name"));
        assertTrue(steps.stream()
                .anyMatch(step ->
                        Yaml.map(step, "with").getOrDefault("java-version", "").equals("${{ matrix.version.java }}")));
        assertTrue(steps.stream()
                .anyMatch(step -> Yaml.map(step, "env")
                        .equals(Map.of(
                                "MAVEN_VERSION", "${{ matrix.version.maven }}",
                                "MAVEN_SHA512", "${{ matrix.version.maven-sha512 }}"))));
    }

    /** The list begins with the oldest pair. Its check notices code that works only with newer versions. */
    @Test
    void thePomNamesTheOldestVersions() throws IOException {
        String pom = read("pom.xml");

        assertEquals(java(pairs.get(0)), element(pom, "maven.compiler.release"));
        assertEquals(maven(pairs.get(0)), element(pom, "version.maven"));
        assertEquals("${version.maven}", element(pom, "maven"));
        assertEquals(
                pairs.stream().map(SupportedVersionsTest::java).sorted().toList(),
                pairs.stream().map(SupportedVersionsTest::java).toList());
    }

    @Test
    void theReadmeNamesAllVersions() throws IOException {
        String java = pairs.stream().map(SupportedVersionsTest::java).collect(Collectors.joining(", "));
        String maven = pairs.stream()
                .map(pair -> maven(pair).replaceFirst("\\.\\d+$", ""))
                .distinct()
                .collect(Collectors.joining(", "))
                .replaceFirst(",|$", " (from " + maven(pairs.get(0)) + " on)$0");
        String readme = read("README.md").replaceAll("\\s+", " ");

        assertEquals("", missing(readme, "| " + java + " | " + maven + " |"));
        for (Object pair : pairs) {
            assertEquals("", missing(readme, "`Java " + java(pair) + ", Maven " + maven(pair) + "`"));
        }
        assertEquals(pairs.size(), readme.split("`Java \\d+, Maven ").length - 1);
    }

    /** The expected text if the file does not contain it. */
    private static String missing(String file, String expected) {
        return file.contains(expected) ? "" : expected;
    }

    /** The content of the element {@code <maven>} stands in {@code <prerequisites>}: research.md, R27. */
    private static String element(String pom, String name) {
        Matcher element =
                Pattern.compile("<" + name + ">([^<]*)</" + name + ">").matcher(pom);
        return element.find() ? element.group(1) : "";
    }

    private static String java(Object pair) {
        return Yaml.value(pair, "java").toString();
    }

    private static String maven(Object pair) {
        return Yaml.value(pair, "maven").toString();
    }

    private static String read(String file) throws IOException {
        return Files.readString(Path.of(file));
    }
}
