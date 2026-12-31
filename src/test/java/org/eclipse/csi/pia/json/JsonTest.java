package org.eclipse.csi.pia.json;

import static java.nio.charset.StandardCharsets.UTF_16BE;
import static java.nio.charset.StandardCharsets.UTF_16LE;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.Charset;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** research.md, R6 and R7: the one library that the plugin brings along, and what it may never pass on. */
class JsonTest {
    private static final List<String> FORMAT = List.of("bomFormat");
    private static final List<String> NAME = List.of("metadata", "component", "name");
    private static final Set<List<String>> WANTED = Set.of(FORMAT, NAME);

    @Test
    void findsTheWantedTextsInALargeDocument() throws JsonProblem {
        String document = """
                {"components": [{"name": "a", "metadata": {"component": {"name": "b"}}}], "bomFormat": "CycloneDX",
                 "metadata": {"name": "c", "component": {"components": [{"name": "d"}], "name": "my-product"}}}
                """;

        assertEquals(Map.of(FORMAT, "CycloneDX", NAME, "my-product"), Json.texts(document.getBytes(UTF_8), WANTED));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{}",
                "[]",
                "\"bomFormat\"",
                "7",
                "[{\"bomFormat\": \"CycloneDX\"}]",
                "{\"bomFormat\": 7, \"metadata\": null}",
                "{\"bomFormat\": [\"CycloneDX\"], \"metadata\": {\"component\": [{\"name\": \"a\"}]}}",
                "{\"metadata.component.name\": \"a\", \"metadata\": {\"component.name\": \"b\"}}",
                "{\"BOMFORMAT\": \"CycloneDX\"}"
            })
    void findsNoTextInAnotherPlaceOrOfAnotherKind(String document) throws JsonProblem {
        assertEquals(Map.of(), Json.texts(document.getBytes(UTF_8), WANTED));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', textBlock = """
            {"bomFormat": "a", "bomFormat": "a"}                            | bomFormat
            {"bomFormat": "a", "bomForma\\u0074": "b"}                      | bomFormat
            {"bomFormat": 1, "bomFormat": "a"}                              | bomFormat
            {"metadata": 1, "metadata": {"component": {"name": "a"}}}       | metadata
            {"metadata": {"component": {}, "component": {"name": "a"}}}     | metadata.component
            {"metadata": {"component": {"name": "a", "name": "b"}}}         | metadata.component.name
            """)
    void refusesASecondPlaceForAWantedText(String document, String name) {
        assertEquals(
                "it states " + name + " twice",
                problemOf(document.getBytes(UTF_8)).split(",")[0]);
    }

    @Test
    void acceptsRepeatedMembersInOtherPlaces() throws JsonProblem {
        String document = "{\"a\": 1, \"a\": 2, \"metadata\": {\"component\": {\"type\": 1, \"type\": 2}}}";

        assertEquals(Map.of(), Json.texts(document.getBytes(UTF_8), WANTED));
    }

    @Test
    void readsASmallObject() throws JsonProblem {
        String document = "{\"a\": \"\\u00e9\", \"b\": [true, false, null, 7, 1.5, {}], \"c\": {\"d\": \"\"}}";

        assertEquals(
                Map.of("a", "é", "b", Arrays.asList(true, false, null, 7, 1.5, Map.of()), "c", Map.of("d", "")),
                Json.object(document.getBytes(UTF_8)));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            ["a"]                  | it is no JSON object
            "a"                    | it is no JSON object
            null                   | it is no JSON object
            {"a": 1, "a": 1}       | it states a member twice, line 1, column 10
            {"b": {"a": 1, "\\u0061": 2}} | it states a member twice, line 1, column 16
            """)
    void refusesASmallDocumentThatIsNoClearObject(String document, String problem) {
        assertEquals(
                problem,
                assertThrows(JsonProblem.class, () -> Json.object(document.getBytes(UTF_8)))
                        .getMessage());
    }

    /** The library quotes the text that it does not understand. It could be a secret in the wrong file. */
    @ParameterizedTest
    @ValueSource(
            strings = {
                "SECRET",
                "{\"a\": SECRET}",
                "{\"a\": \"b\" SECRET}",
                "{\"SECRET",
                "{\"a\": \"SECRET",
                "{\"a\": \"SECRET\u0001\"}",
                "{\"a\": \"\\SECRET\"}",
                "{\"a\": \"\\uSECRET\"}",
                "{\"a\": 01SECRET}",
                "{'SECRET': 1}",
                "{} SECRET",
                "{}{\"a\": \"SECRET\"}",
                "// SECRET\n{}",
                "{\"SECRET\": 1, \"SECRET\": 1,}",
                "{\"a\": [\"SECRET\"}",
                "\n\n<bom>SECRET</bom>",
                ""
            })
    void aProblemNamesOnlyTheLineAndTheColumn(String document) {
        for (String problem : List.of(
                problemOf(document.getBytes(UTF_8)),
                assertThrows(JsonProblem.class, () -> Json.object(document.getBytes(UTF_8)))
                        .getMessage())) {
            assertFalse(problem.contains("SECRET"), problem);
            assertEquals("", problem.replaceFirst("it is empty|(it [a-zA-Z8 -]+, line \\d+, column \\d+)", ""));
        }
        JsonProblem problem = assertThrows(JsonProblem.class, () -> Json.texts(document.getBytes(UTF_8), WANTED));
        assertNull(problem.getCause());
        assertEquals(0, problem.getSuppressed().length);
    }

    @Test
    void namesTheRightPlace() {
        assertEquals(
                "it is not well-formed JSON, line 3, column 8",
                problemOf("{\n  \"a\": 1,\n  \"b\": x\n}".getBytes(UTF_8)));
        assertEquals(
                "it goes on after the end of the JSON text, line 2, column 1", problemOf("{}\n{}".getBytes(UTF_8)));
    }

    @Test
    void acceptsAByteOrderMark() throws JsonProblem {
        byte[] document = "\uFEFF{\"bomFormat\": \"é\"}".getBytes(UTF_8);

        assertEquals(Map.of(FORMAT, "é"), Json.texts(document, WANTED));
        assertEquals(Map.of("bomFormat", "é"), Json.object(document));
    }

    @Test
    void refusesOtherEncodings() {
        String document = "{\"bomFormat\": \"é\"}";
        List<Charset> others = List.of(UTF_16BE, UTF_16LE, Charset.forName("UTF-32BE"), Charset.forName("UTF-32LE"));
        for (Charset other : others) {
            assertEquals("it is not encoded in UTF-8", problemOf(document.getBytes(other)));
            assertEquals("it is not encoded in UTF-8", problemOf(("\uFEFF" + document).getBytes(other)));
            // With ASCII characters only, the bytes are also well-formed UTF-8.
            assertEquals(
                    "it is not encoded in UTF-8",
                    problemOf(document.replace('é', 'e').getBytes(other)));
        }
        assertEquals("it is not encoded in UTF-8", problemOf(document.getBytes(Charset.forName("ISO-8859-1"))));
        assertEquals("it is not encoded in UTF-8", problemOf(document.getBytes(Charset.forName("Cp1047"))));
    }

    /** A cut character, one in a form that is too long, half a pair, and a number above the last character. */
    @ParameterizedTest
    @ValueSource(strings = {"C3", "C080", "EDA080", "F4908080", "FF"})
    void refusesBytesThatAreNoUtf8(String hex) {
        byte[] start = "{\"a\": \"".getBytes(UTF_8);
        byte[] wrong = HexFormat.of().parseHex(hex);
        byte[] document = Arrays.copyOf(start, start.length + wrong.length + 2);
        System.arraycopy(wrong, 0, document, start.length, wrong.length);
        document[document.length - 2] = '"';
        document[document.length - 1] = '}';

        assertEquals("it is not encoded in UTF-8", problemOf(document));
        byte[] behindManyCharacters = Arrays.copyOf(" ".repeat(20_000).getBytes(UTF_8), 20_000 + document.length);
        System.arraycopy(document, 0, behindManyCharacters, 20_000, document.length);
        assertEquals("it is not encoded in UTF-8", problemOf(behindManyCharacters));
    }

    /** So deep that a file could otherwise fill the memory or the stack. */
    @Test
    void acceptsOneThousandLevels() throws JsonProblem {
        for (String[] brackets : List.of(new String[] {"[", "]"}, new String[] {"{\"b\":", "}"})) {
            String document = "{\"a\":" + brackets[0].repeat(999) + "1" + brackets[1].repeat(999) + "}";

            assertEquals(Map.of(), Json.texts(document.getBytes(UTF_8), WANTED));
            assertEquals(1, Json.object(document.getBytes(UTF_8)).size());
        }
    }

    @Test
    void refusesOneMoreLevel() {
        String document = "{\"a\":" + "[".repeat(1000) + "]".repeat(1000) + "}";

        assertEquals("it is nested deeper than 1000 levels", problemOf(document.getBytes(UTF_8)));
        assertEquals(
                "it is nested deeper than 1000 levels",
                problemOf("[".repeat(5_000_000).getBytes(UTF_8)));
        assertThrows(JsonProblem.class, () -> Json.object(document.getBytes(UTF_8)));
    }

    /** The library limits names to 50000 characters, texts to 100 million and numbers to 1000 digits by default. */
    @Test
    void acceptsVeryLongTexts() throws JsonProblem {
        String text = "c".repeat(101_000_000);
        String document =
                "{\"" + "a".repeat(60_000) + "\": " + "7".repeat(2_000) + ", \"bomFormat\": \"" + text + "\"}";

        assertEquals(
                text.length(),
                Json.texts(document.getBytes(UTF_8), WANTED).get(FORMAT).length());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "my-product", "a\"b\\c/d", "\n\t\u0000\u001F", "é 東京 😀 \u2028", "</script>"})
    void writesATextThatEveryReaderUnderstands(String text) throws JsonProblem {
        String written = Json.text(text);

        assertEquals(Map.of("a", text), Json.object(("{\"a\":" + written + "}").getBytes(UTF_8)));
        assertFalse(written.chars().anyMatch(character -> character < ' '), written);
    }

    private static String problemOf(byte[] document) {
        return assertThrows(JsonProblem.class, () -> Json.texts(document, WANTED))
                .getMessage();
    }
}
