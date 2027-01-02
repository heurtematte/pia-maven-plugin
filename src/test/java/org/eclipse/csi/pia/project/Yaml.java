package org.eclipse.csi.pia.project;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Reads the part of YAML that the files of this project use: maps and lists with one entry in each line, short lists in
 * brackets, simple texts, and blocks after {@code |}. It refuses everything else. A rule therefore never judges a file
 * that GitHub understands in another way.
 */
final class Yaml {
    private static final Pattern ENTRY = Pattern.compile("([\\w./-]+):(?: +(.*))?");
    private static final Pattern QUOTED = Pattern.compile("(?:\"([^\"\\\\]*)\"|'([^']*)')(?: +#.*)?");

    /** A text without quotes that means something else in YAML. */
    private static final Pattern NO_TEXT = Pattern.compile("[&*!%@`?>|\\[\\]{},#\"'].*|[-:]( .*)?|.*:( .*)?");

    private final List<String> lines;
    private int next;

    private Yaml(String text) {
        lines = new ArrayList<>(text.lines().toList());
    }

    static Map<String, Object> parse(String text) {
        // Among others, a tab and the characters that only some programs read as the end of a line.
        if (!text.matches("[\\n -~]*")) {
            throw new IllegalArgumentException("a character that is not allowed");
        }
        Yaml yaml = new Yaml(text);
        yaml.skipEmptyLines();
        Map<String, Object> result = yaml.readMap(0);
        if (yaml.next < yaml.lines.size()) {
            throw yaml.problem("unexpected indentation");
        }
        return result;
    }

    /** An entry of a map. It is an empty text if there is none. */
    static Object value(Object map, String key) {
        return map instanceof Map<?, ?> entries && entries.containsKey(key) ? entries.get(key) : "";
    }

    /** An entry of a map that is a map itself. It is empty if there is none. */
    @SuppressWarnings("unchecked")
    static Map<String, Object> map(Object map, String key) {
        return value(map, key) instanceof Map<?, ?> entries ? (Map<String, Object>) entries : Map.of();
    }

    /** An entry of a map that is a list. It is empty if there is none. */
    static List<?> list(Object map, String key) {
        return value(map, key) instanceof List<?> entries ? entries : List.of();
    }

    /** All keys and values in a part of a file. */
    static Stream<String> texts(Object part) {
        if (part instanceof Map<?, ?> map) {
            return map.entrySet().stream()
                    .flatMap(entry -> Stream.concat(Stream.of(entry.getKey().toString()), texts(entry.getValue())));
        }
        return part instanceof List<?> list ? list.stream().flatMap(Yaml::texts) : Stream.of(String.valueOf(part));
    }

    private Map<String, Object> readMap(int indent) {
        Map<String, Object> map = new LinkedHashMap<>();
        while (isAt(indent)) {
            Matcher entry = ENTRY.matcher(current().substring(indent));
            if (!entry.matches()) {
                throw problem("no entry of a map");
            }
            if (map.containsKey(entry.group(1))) {
                throw problem("a second entry " + entry.group(1));
            }
            map.put(entry.group(1), value(entry.group(2) == null ? "" : entry.group(2), indent));
        }
        return map;
    }

    private List<Object> readList(int indent) {
        List<Object> list = new ArrayList<>();
        while (isAt(indent)) {
            if (!current().startsWith("- ", indent)) {
                throw problem("no entry of a list");
            }
            String entry = current().substring(indent + 2);
            if (ENTRY.matcher(entry).matches()) {
                lines.set(next, " ".repeat(indent + 2) + entry);
                list.add(readMap(indent + 2));
            } else {
                list.add(value(entry, indent));
            }
        }
        return list;
    }

    /** The value that begins in the current line. If nothing stands there, it can follow further to the right. */
    private Object value(String text, int indent) {
        String plain = QUOTED.matcher(text).matches()
                ? text
                : text.replaceFirst("(^| +)#.*", "").strip();
        if (plain.equals("|")) {
            return readBlock(indent);
        }
        Object value = plain.isEmpty() ? "" : inline(plain);
        next++;
        skipEmptyLines();
        if (plain.isEmpty() && next < lines.size() && indentation() > indent) {
            return current().strip().startsWith("- ") ? readList(indentation()) : readMap(indentation());
        }
        return value;
    }

    private Object inline(String text) {
        if (text.equals("{}")) {
            return Map.of();
        }
        if (text.equals("[]")) {
            return List.of();
        }
        if (text.matches("\\[.+]")) {
            return Stream.of(text.substring(1, text.length() - 1).split(", *"))
                    .map(this::text)
                    .toList();
        }
        return text(text);
    }

    private String text(String text) {
        Matcher quoted = QUOTED.matcher(text);
        if (quoted.matches()) {
            return quoted.group(1) == null ? quoted.group(2) : quoted.group(1);
        }
        if (NO_TEXT.matcher(text).matches()) {
            throw problem("no simple text");
        }
        return text;
    }

    private String readBlock(int indent) {
        StringBuilder block = new StringBuilder();
        next++;
        int margin = next < lines.size() ? indentation() : 0;
        while (next < lines.size() && (current().isBlank() || indentation() > indent)) {
            if (!current().isBlank() && indentation() < margin) {
                throw problem("unexpected indentation");
            }
            block.append(current().isBlank() ? "" : current().substring(margin)).append('\n');
            next++;
        }
        skipEmptyLines();
        // YAML keeps only one line break at the end of a block.
        return block.toString().replaceFirst("\\n+$", "\n");
    }

    private void skipEmptyLines() {
        while (next < lines.size() && current().matches(" *(#.*)?")) {
            next++;
        }
    }

    private boolean isAt(int indent) {
        return next < lines.size() && indentation() == indent;
    }

    private int indentation() {
        return current().length() - current().stripLeading().length();
    }

    private String current() {
        return lines.get(next);
    }

    private IllegalArgumentException problem(String what) {
        return new IllegalArgumentException("line " + (next + 1) + ": " + what);
    }
}
