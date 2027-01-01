package org.eclipse.csi.pia.project;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.cyclonedx.Version;
import org.cyclonedx.exception.ParseException;
import org.cyclonedx.parsers.JsonParser;
import org.eclipse.csi.pia.samples.Sample;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** FR-031: the SBOMs of the tests follow the schema of the version of CycloneDX that they state. */
class SampleSbomsTest {
    private static List<ParseException> problems(String sbom, String version) throws IOException {
        return new JsonParser().validate(sbom, Version.fromVersionString(version));
    }

    private static String file(String version) throws IOException {
        return Files.readString(Path.of("src/test/resources/sbom/valid-" + version + ".json"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.4", "1.5", "1.6", "1.7"})
    void theValidOnesAreValid(String version) throws IOException {
        assertEquals(List.of(), problems(file(version), version));
        assertEquals(List.of(), problems(Sample.sbomText("my-product", "1.1.0", version), version));
    }

    @Test
    void theCheckFindsAMistake() throws IOException {
        assertFalse(problems(Sample.sbomText(null, "1.1.0", "1.6"), "1.6").isEmpty());
        // The file uses a member that is new in the version 1.7.
        assertFalse(problems(file("1.7"), "1.6").isEmpty());
    }
}
