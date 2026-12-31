package org.eclipse.csi.pia.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Rule 4 of messages.md, "Rules for every message" (003, FR-029), and the names that PIA accepts (FR-016). */
class TextTest {
    private static final String TOKEN = "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJhIn0.c2lnbmF0dXJlLW9mLWEtdG9rZW4";

    /** A text in quotes on one line, without a control or invisible character and without {@code ::} or {@code ##}. */
    private static final Pattern HARMLESS = Pattern.compile("\"(?!.*(::|##))[^\"\\p{C}\\p{Zl}\\p{Zp}]*\"");

    @ParameterizedTest
    @ValueSource(
            ints = {
                0, '\t', '\n', '\r', 0x1B, 0x7F, 0x85, 0x9B, // control characters
                0xAD, 0x200B, 0x200D, 0x2060, 0xFEFF, // invisible ones
                0xA0, 0x2003, 0x2028, 0x2029, 0x3000, // other spaces and line breaks
                0x200E, 0x202A, 0x202E, 0x2066, 0x2069, // for the direction of writing
                0x0378, 0xD800, 0xDFFF, 0xE000, 0xFFFF, // without a meaning of their own
                '"', '\\'
            })
    void writesACharacterThatCanDeceiveAsAnEscape(int character) {
        assertEquals("\"a\\u%04Xb\"".formatted(character), Text.name("a" + Character.toString(character) + "b"));
    }

    @Test
    void writesACharacterOutsideOfTheFirstPlaneAsTwoEscapes() {
        assertEquals("\"\\uDB40\\uDC41\"", Text.name(Character.toString(0xE0041)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"my-product 1.1.0", "Żółć Ελλάδα", "עברית العربية", "東京 서울", "😀 𝒜", "e\u0301", ""})
    void keepsLettersOfAllLanguages(String text) {
        assertEquals('"' + text + '"', Text.name(text));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "::error::a,            :\\u003Aerror:\\u003Aa",
        "a ##[error]b,          a #\\u0023[error]b",
        ":::::,                 :\\u003A:\\u003A:",
        "a:b#c: d,              a:b#c: d",
        "https://a.example:1/#, https://a.example:1/#"
    })
    void writesTheSecondOfTwoColonsOrHashSignsAsAnEscape(String text, String expected) {
        assertEquals('"' + expected + '"', Text.name(text));
    }

    @Test
    void noCharacterAndNoCombinationOfThemStaysDangerous() {
        List<String> dangerous = new ArrayList<>();
        for (int character = 0; character <= Character.MAX_CODE_POINT; character++) {
            check(Character.toString(character), dangerous);
        }
        Random random = new Random(1);
        int[] characters = {':', '#', '"', '\\', '\n', '\r', 0x1B, 0x2028, 0xD83D, 0xDE00, 'u', 'a'};
        for (int i = 0; i < 100_000; i++) {
            StringBuilder text = new StringBuilder();
            random.ints(12, 0, characters.length).forEach(n -> text.append((char) characters[n]));
            check(text.toString(), dangerous);
        }

        assertEquals(List.of(), dangerous);
    }

    private static void check(String text, List<String> dangerous) {
        if (!HARMLESS.matcher(Text.name(text)).matches()) {
            dangerous.add(Text.name(text));
        }
    }

    @Test
    void showsThatALongTextWasCut() {
        assertEquals('"' + "a".repeat(200) + '"', Text.name("a".repeat(200)));
        assertEquals('"' + "a".repeat(200) + "\" (cut, it has 201 characters)", Text.name("a".repeat(201)));
        assertEquals('"' + "a".repeat(500) + '"', Text.explanation("a".repeat(500)));
        assertEquals('"' + "a".repeat(500) + "\" (cut, it has 70000 characters)", Text.explanation("a".repeat(70_000)));
    }

    /** One of these signs consists of two characters of Java. */
    @Test
    void neverCutsASignInTwo() {
        assertEquals('"' + "😀".repeat(200) + "\" (cut, it has 300 characters)", Text.name("😀".repeat(300)));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                TOKEN,
                "The token " + TOKEN + " was refused",
                "eyJhbGciOiJS",
                "[c2lnbmF0dXJl]",
                "W9mLWEtdG9rZW4",
                "Authorization: Bearer eyJhbGciOiJSUzI1NiJ9...",
                "eyJh bGci\nOiJS",
                "eyJh-bGci_OiJS",
                "e.y.J.h.b.G.c.i.O.i.J.S",
                "\"eyJh\" + \"bGciOiJS\"",
                "%65%79%4AhbGciOiJS",
                "%2565yJhbGciOiJS",
                "%6%35yJhbGciOiJS"
            })
    void leavesOutATextThatContainsAPieceOfTheToken(String text) {
        assertEquals("", Text.withoutSecret(text, TOKEN));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "eyJhbGciOiJ",
                "Token has expired",
                "No product my-product is registered in this project",
                "https://sbom.example.org/api/v1/bom/token/2f1c0a54-6a5e-4d0f-8c5c-0d6f1f6f7d3e",
                "100% of the claims: 5%, %zz and %4"
            })
    void keepsEveryOtherText(String text) {
        assertEquals(text, Text.withoutSecret(text, TOKEN));
    }

    @Test
    void staysFastForALongAnswer() {
        String text = "%25".repeat(20_000) + "a".repeat(5_000);

        assertEquals(text, assertTimeout(Duration.ofSeconds(5), () -> Text.withoutSecret(text, "a1".repeat(32_000))));
    }

    /** PIA checks names with {@code str.isprintable()} of Python. */
    @ParameterizedTest
    @ValueSource(strings = {"", "my product", "Ελλάδα", "a\"b\\c", "::", "😀", "\u0378"})
    void acceptsAPrintableName(String name) {
        assertTrue(Text.isPrintable(name));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, '\t', '\n', 0x7F, 0xA0, 0xAD, 0x200B, 0x200D, 0x2028, 0x202E, 0x3000, 0xD800, 0xE000})
    void refusesANameThatCannotBePrinted(int character) {
        assertFalse(Text.isPrintable("a" + Character.toString(character)));
    }
}
