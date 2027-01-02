package org.eclipse.csi.pia.project;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * SEC-020b: a project copies the version of the plugin from the examples and the pages. In a release, all of them
 * therefore name this release.
 */
class ExampleVersionsTest {
    /** The version in a command, in a POM and in the name of a file. */
    private static final Pattern VERSION =
            Pattern.compile("pia-maven-plugin(?::|</artifactId>\\s*<version>|/|-)(\\d+(?:\\.\\d+)*(?:-[A-Z]\\w*)?)");

    @Test
    void theExamplesNameTheVersionOfTheProject() throws IOException {
        Matcher version = Pattern.compile("<artifactId>pia-maven-plugin</artifactId>\\s*<version>([^<]+)</version>")
                .matcher(Files.readString(Path.of("pom.xml")));
        assertTrue(version.find());

        assertEquals(List.of(), problems(version.group(1), files()));
    }

    @Test
    void everyExampleThatCallsThePluginNamesAVersion() throws IOException {
        Map<String, String> files = files();

        for (String file : List.of(
                "README.md",
                "docs/publishing.md",
                "docs/examples/project-pom.xml",
                "docs/examples/multi-module-pom.xml",
                "docs/examples/publish/pom.xml",
                "docs/examples/parent-pom.xml",
                "docs/examples/github-actions.yml",
                "docs/examples/gitlab-ci.yml",
                "docs/examples/Jenkinsfile",
                "docs/examples/other-platform.sh",
                "docs/examples/end-to-end.yml",
                "docs/examples/staged-release.yml",
                "docs/examples/github-packages/checksums.sha1",
                "docs/security.md")) {
            assertFalse(versions(files.get(file)).isEmpty(), file);
        }
    }

    @Test
    void aReleaseHasToBeNamedEverywhere() {
        Map<String, String> files = new TreeMap<>(Map.of(
                "command", "mvn org.eclipse.csi:pia-maven-plugin:1.2.0:publish-sbom",
                "pom", "<artifactId>pia-maven-plugin</artifactId>\n  <version>1.2.0</version>",
                "checksums", "0a  org/eclipse/csi/pia-maven-plugin/1.2.0/pia-maven-plugin-1.2.0.jar"));

        assertEquals(List.of(), problems("1.2.0", files));
        assertEquals(
                List.of("checksums: 1.2.0", "checksums: 1.2.0", "command: 1.2.0", "pom: 1.2.0"),
                problems("1.2.1", files));
    }

    @Test
    void aVersionThatIsNoReleaseIsNotCompared() {
        Map<String, String> files = Map.of("command", "org.eclipse.csi:pia-maven-plugin:1.2.0:publish-sbom");

        assertEquals(List.of(), problems("1.2.1-SNAPSHOT", files));
        assertEquals(List.of(), problems("2.0.0-RC1", files));
    }

    private static List<String> problems(String version, Map<String, String> files) {
        List<String> problems = new ArrayList<>();
        if (!version.contains("-")) {
            files.forEach((file, text) -> versions(text).stream()
                    .filter(named -> !named.equals(version))
                    .forEach(named -> problems.add(file + ": " + named)));
        }
        return problems;
    }

    private static List<String> versions(String text) {
        return VERSION.matcher(text).results().map(found -> found.group(1)).toList();
    }

    private static Map<String, String> files() throws IOException {
        Map<String, String> files = new TreeMap<>();
        try (Stream<Path> docs = Files.walk(Path.of("docs"))) {
            for (Path file : Stream.concat(Stream.of(Path.of("README.md")), docs.filter(Files::isRegularFile))
                    .toList()) {
                files.put(file.toString(), Files.readString(file));
            }
        }
        return files;
    }
}
