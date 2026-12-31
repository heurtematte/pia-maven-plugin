package org.eclipse.csi.pia.text;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

/**
 * Cleans text from outside before a message shows it. Such a text comes from a server, from an SBOM, from the audience
 * of a token or from the name of a file.
 */
public final class Text {
    private static final int LONGEST_NAME = 200;
    private static final int LONGEST_EXPLANATION = 500;

    /** Whoever sees so many characters of a secret in a row knows a part of it that matters. */
    private static final int PIECE = 12;

    private static final Pattern ESCAPE = Pattern.compile("%([0-9A-Fa-f]{2})");

    private Text() {}

    /**
     * Shows a name, a path or a request ID.
     *
     * @param text a text from outside
     * @return the cleaned text in quotes, cut after 200 characters
     */
    public static String name(String text) {
        return quote(text, LONGEST_NAME);
    }

    /**
     * Shows an explanation or an address.
     *
     * @param text a text from outside
     * @return the cleaned text in quotes, cut after 500 characters
     */
    public static String explanation(String text) {
        return quote(text, LONGEST_EXPLANATION);
    }

    /**
     * Leaves out a text that repeats a secret. A server can also change its form, so only letters and digits count, and
     * percent escapes are undone.
     *
     * @param text a text of a server
     * @param secret the token that the server has received
     * @return the unchanged text, or an empty one if it contains any piece of 12 characters of the secret
     */
    public static String withoutSecret(String text, String secret) {
        Set<String> pieces = pieces(secret);
        pieces.retainAll(pieces(text));
        return pieces.isEmpty() ? text : "";
    }

    /**
     * Tells whether PIA accepts a name, by the rule of {@code str.isprintable()} in Python.
     *
     * @param name the name or the version of a product
     * @return whether every character can be printed. A character that this version of Java does not know is left to PIA
     */
    public static boolean isPrintable(String name) {
        return name.codePoints()
                .allMatch(character -> isPrintable(character) || Character.getType(character) == Character.UNASSIGNED);
    }

    private static boolean isPrintable(int character) {
        return switch (Character.getType(character)) {
            case Character.CONTROL,
                    Character.FORMAT,
                    Character.SURROGATE,
                    Character.PRIVATE_USE,
                    Character.UNASSIGNED,
                    Character.LINE_SEPARATOR,
                    Character.PARAGRAPH_SEPARATOR -> false;
            case Character.SPACE_SEPARATOR -> character == ' ';
            default -> true;
        };
    }

    private static String quote(String text, int limit) {
        StringBuilder clean = new StringBuilder("\"");
        int[] characters = text.codePoints().limit(limit).toArray();
        int previous = 0;
        for (int character : characters) {
            // A CI platform can read "::" or "##" as the beginning of a command, wherever it stands in a line.
            boolean command = character == previous && (character == ':' || character == '#');
            if (isPrintable(character) && !command && character != '"' && character != '\\') {
                clean.appendCodePoint(character);
                previous = character;
            } else {
                for (char part : Character.toChars(character)) {
                    clean.append(String.format("\\u%04X", (int) part));
                }
                previous = 0;
            }
        }
        clean.append('"');
        int length = text.codePointCount(0, text.length());
        return length > limit ? clean + " (cut, it has " + length + " characters)" : clean.toString();
    }

    private static Set<String> pieces(String text) {
        String letters = withoutPercentEscapes(text).replaceAll("[^A-Za-z0-9]", "");
        Set<String> pieces = new HashSet<>();
        IntStream.rangeClosed(0, letters.length() - PIECE)
                .forEach(start -> pieces.add(letters.substring(start, start + PIECE)));
        return pieces;
    }

    /** Also undoes an escape that appears only when another one is undone, such as in {@code %2541}. */
    private static String withoutPercentEscapes(String text) {
        StringBuilder result = new StringBuilder();
        for (char character : text.toCharArray()) {
            result.append(character);
            Matcher escape = ESCAPE.matcher(result.substring(Math.max(0, result.length() - 3)));
            while (escape.matches()) {
                result.setLength(result.length() - 3);
                result.append((char) Integer.parseInt(escape.group(1), 16));
                escape.reset(result.substring(Math.max(0, result.length() - 3)));
            }
        }
        return result.toString();
    }
}
