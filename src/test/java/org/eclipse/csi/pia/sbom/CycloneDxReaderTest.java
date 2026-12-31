package org.eclipse.csi.pia.sbom;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** research.md, R7: which files the plugin accepts, and what it says about the others. */
class CycloneDxReaderTest {
    private static final Path FILES = Path.of("src/test/resources/sbom");

    /** Stands in the wrong files. No message may show it. */
    private static final String CONTENT = "secret-7f3a91c4";

    @TempDir
    private Path folder;

    private Path file(String content) throws IOException {
        return Files.writeString(folder.resolve("bom.json"), content);
    }

    private static String problemOf(Path file) {
        SbomProblem problem = assertThrows(SbomProblem.class, () -> CycloneDxReader.read(file));
        assertNull(problem.getCause());
        assertFalse(problem.getMessage().contains(CONTENT), problem.getMessage());
        return problem.getMessage();
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.4", "1.5", "1.6", "1.7"})
    void readsTheSupportedVersions(String version) throws Exception {
        Path file = FILES.resolve("valid-" + version + ".json");

        CheckedSbom sbom = CycloneDxReader.read(file);

        assertArrayEquals(Files.readAllBytes(file), sbom.content());
        assertEquals(Files.size(file), sbom.size());
        assertEquals(version, sbom.specVersion());
        assertEquals("my-product", sbom.statedName());
        assertEquals("1.1.0", sbom.statedVersion());
    }

    @Test
    void namesTheChecksumOfTheContent() throws Exception {
        CheckedSbom sbom = CycloneDxReader.read(file("{\"bomFormat\":\"CycloneDX\",\"specVersion\":\"1.6\"}"));

        assertEquals("20b5397e8c658dd61fca0ec2ea9a3841f979716daace2ab4ff747648d9bf9d18", sbom.sha256());
    }

    /** FR-011: an older or a later version is the business of PIA. */
    @ParameterizedTest
    @ValueSource(strings = {"1.2", "1.8", "2.0", "a new one"})
    void acceptsEveryOtherVersion(String version) throws Exception {
        CheckedSbom sbom =
                CycloneDxReader.read(file("{\"bomFormat\":\"CycloneDX\",\"specVersion\":\"" + version + "\"}"));

        assertEquals(version, sbom.specVersion());
    }

    /** Whether they are needed depends on the options (FR-016). */
    @Test
    void acceptsAFileWithoutANameOrAVersion() throws Exception {
        for (String component : new String[] {"{}", "null", "[]", "{\"name\":1,\"version\":null}"}) {
            CheckedSbom sbom = CycloneDxReader.read(file("{\"bomFormat\":\"CycloneDX\",\"specVersion\":\"1.6\","
                    + "\"metadata\":{\"component\":" + component + "}}"));

            assertEquals("", sbom.statedName());
            assertEquals("", sbom.statedVersion());
        }
    }

    /** Only the component of the metadata is the product. */
    @Test
    void takesNameAndVersionFromTheRightPlace() throws Exception {
        CheckedSbom sbom = CycloneDxReader.read(file("""
                {"bomFormat": "CycloneDX", "specVersion": "1.6", "name": "a", "metadata.component.name": "b",
                 "components": [{"name": "c", "version": "3"}, {"name": "c", "version": "3"}],
                 "metadata": {"name": "d", "component.name": "e",
                              "component": {"components": [{"name": "f"}], "name": "right", "version": "1"},
                              "tools": {"components": [{"name": "g", "version": "7"}]}}}
                """));

        assertEquals("right", sbom.statedName());
        assertEquals("1", sbom.statedVersion());
    }

    @Test
    void acceptsAByteOrderMarkAndSendsItToo() throws Exception {
        Path file = file("\uFEFF{\"bomFormat\":\"CycloneDX\",\"specVersion\":\"1.6\"}");

        assertArrayEquals(Files.readAllBytes(file), CycloneDxReader.read(file).content());
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "empty.json                          | it is empty",
                "no-json.json                        | it is not well-formed JSON, line 1, column 1",
                "cyclonedx.xml                       | it is not well-formed JSON, line 1, column 1",
                "cut-off.json                        | it is not well-formed JSON, line 5, column 1",
                "two-values.json                     | it goes on after the end of the JSON text, line 2, column 1",
                "utf-16.json                         | it is not encoded in UTF-8",
                "latin-1.json                        | it is not encoded in UTF-8",
                "list.json                           | it does not say that it is a CycloneDX SBOM (bomFormat)",
                "no-format.json                      | it does not say that it is a CycloneDX SBOM (bomFormat)",
                "other-format.json                   | it does not say that it is a CycloneDX SBOM (bomFormat)",
                "format-in-lower-case.json           | it does not say that it is a CycloneDX SBOM (bomFormat)",
                "spdx.json                           | it does not say that it is a CycloneDX SBOM (bomFormat)",
                "no-version-of-cyclonedx.json        | it does not state its version of CycloneDX (specVersion)",
                "blank-version-of-cyclonedx.json     | it does not state its version of CycloneDX (specVersion)",
                "number-as-version-of-cyclonedx.json | it does not state its version of CycloneDX (specVersion)",
                "repeated-format.json                | it states bomFormat twice, line 1, column 29",
                "repeated-version-of-cyclonedx.json  | it states specVersion twice, line 1, column 51",
                "repeated-metadata.json              | it states metadata twice, line 1, column 154",
                "repeated-component.json             | it states metadata.component twice, line 1, column 152",
                "repeated-name.json                  | it states metadata.component.name twice, line 1, column 107",
                "repeated-version.json               | it states metadata.component.version twice, line 1, column 110"
            })
    void saysWhyAFileIsRefused(String file, String problem) {
        assertEquals(problem, problemOf(FILES.resolve("wrong").resolve(file)));
    }

    /** A wrong file that no test uses would look like a covered case. */
    @Test
    void usesEveryWrongFile() throws Exception {
        CsvSource rows = CycloneDxReaderTest.class
                .getDeclaredMethod("saysWhyAFileIsRefused", String.class, String.class)
                .getAnnotation(CsvSource.class);
        Set<String> used = Stream.of(rows.value())
                .map(row -> row.replaceFirst(" *\\|.*", ""))
                .collect(Collectors.toCollection(TreeSet::new));
        try (Stream<Path> files = Files.list(FILES.resolve("wrong"))) {
            assertEquals(
                    used,
                    files.map(file -> file.getFileName().toString()).collect(Collectors.toCollection(TreeSet::new)));
        }
    }

    @Test
    void refusesAFileThatIsNestedTooDeeply() throws IOException {
        String start = "{\"bomFormat\":\"CycloneDX\",\"specVersion\":\"1.6\",\"a\":";

        assertEquals(
                "it is nested deeper than 1000 levels",
                problemOf(file(start + "[".repeat(1000) + "]".repeat(1000) + "}")));
    }

    @Test
    void refusesWhatIsNoFile() {
        assertEquals("it does not exist", problemOf(folder.resolve("missing.json")));
        assertEquals("it is a folder", problemOf(folder));
    }

    @Test
    @Timeout(value = 10, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    @DisabledOnOs(OS.WINDOWS)
    void refusesANamedPipeInsteadOfWaitingForIt() throws Exception {
        Path pipe = folder.resolve("pipe");
        assertEquals(0, new ProcessBuilder("mkfifo", pipe.toString()).start().waitFor());

        assertEquals("it is no regular file", problemOf(pipe));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void followsALink() throws Exception {
        Path file = file("{\"bomFormat\":\"CycloneDX\",\"specVersion\":\"1.6\"}");
        Path link = Files.createSymbolicLink(folder.resolve("link.json"), file);
        Path broken = Files.createSymbolicLink(folder.resolve("broken.json"), folder.resolve("missing.json"));

        assertEquals("1.6", CycloneDxReader.read(link).specVersion());
        assertEquals("it does not exist", problemOf(broken));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void refusesAFileThatNobodyMayRead() throws Exception {
        Path file = file("{}");
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("---------"));
        assumeFalse(Files.isReadable(file), "The user root may read every file");

        assertEquals("it cannot be read", problemOf(file));
    }
}
