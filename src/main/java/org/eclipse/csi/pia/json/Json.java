package org.eclipse.csi.pia.json;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CoderResult;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.core.ObjectReadContext;
import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.TokenStreamLocation;
import tools.jackson.core.exc.StreamConstraintsException;
import tools.jackson.core.io.JsonStringEncoder;
import tools.jackson.core.json.JsonFactory;

/**
 * Reads and writes JSON. No other class uses the library, because its exceptions quote the text that they complain
 * about, and a wrong file or answer can contain a secret.
 */
public final class Json {
    private static final int DEEPEST = 1000;

    /** Only the depth is limited. A large file is no reason to refuse it. */
    private static final JsonFactory JSON = JsonFactory.builder()
            .streamReadConstraints(StreamReadConstraints.builder()
                    .maxNestingDepth(DEEPEST)
                    .maxNumberLength(Integer.MAX_VALUE)
                    .maxStringLength(Integer.MAX_VALUE)
                    .maxNameLength(Integer.MAX_VALUE)
                    .build())
            .build();

    private Json() {}

    /**
     * Writes a text.
     *
     * @param text any text
     * @return the text as a JSON value, with its quotes
     */
    public static String text(String text) {
        StringBuilder json = new StringBuilder("\"");
        JsonStringEncoder.getInstance().quoteAsString(text, json);
        return json.append('"').toString();
    }

    /**
     * Goes through a document of any size and keeps only a few of its texts.
     *
     * @param document the complete document
     * @param wanted the paths of the texts, each as the names of its members from the outside to the inside
     * @return the texts that exist. A value of another kind counts as missing
     * @throws JsonProblem if the document is not one JSON text in UTF-8, or if a wanted path is not clear because one of
     *     its members is repeated
     */
    public static Map<List<String>, String> texts(byte[] document, Set<List<String>> wanted) throws JsonProblem {
        Set<List<String>> onTheWay = new HashSet<>();
        for (List<String> path : wanted) {
            for (int length = 1; length < path.size(); length++) {
                onTheWay.add(path.subList(0, length));
            }
        }
        Map<List<String>, String> found = new HashMap<>();
        read(document, (json, first) -> {
            if (first == JsonToken.START_OBJECT) {
                collect(json, List.of(), onTheWay, wanted, new HashSet<>(), found);
            } else {
                json.skipChildren();
            }
        });
        return found;
    }

    private static void collect(
            JsonParser json,
            List<String> parent,
            Set<List<String>> onTheWay,
            Set<List<String>> wanted,
            Set<List<String>> seen,
            Map<List<String>, String> found)
            throws JsonProblem {
        while (json.nextToken() == JsonToken.PROPERTY_NAME) {
            List<String> path = new ArrayList<>(parent);
            path.add(json.currentName());
            if ((onTheWay.contains(path) || wanted.contains(path)) && !seen.add(path)) {
                throw problem("it states " + String.join(".", path) + " twice", json.currentTokenLocation());
            }
            JsonToken value = json.nextToken();
            if (value == JsonToken.START_OBJECT && onTheWay.contains(path)) {
                collect(json, path, onTheWay, wanted, seen, found);
            } else if (value == JsonToken.VALUE_STRING && wanted.contains(path)) {
                found.put(path, json.getString());
            } else {
                json.skipChildren();
            }
        }
    }

    /**
     * Reads a small document as a whole, such as a part of a token or the answer of a server.
     *
     * @param document the complete document
     * @return its members. Their values are maps, lists, texts, numbers, booleans or null
     * @throws JsonProblem if the document is not one JSON object in UTF-8, or if an object in it repeats a member
     */
    public static Map<String, Object> object(byte[] document) throws JsonProblem {
        Map<String, Object> members = new LinkedHashMap<>();
        read(document, (json, first) -> {
            if (first == JsonToken.START_OBJECT) {
                readMembers(json, members);
            } else {
                throw new JsonProblem("it is no JSON object");
            }
        });
        return members;
    }

    private static void readMembers(JsonParser json, Map<String, Object> members) throws JsonProblem {
        while (json.nextToken() == JsonToken.PROPERTY_NAME) {
            String name = json.currentName();
            if (members.containsKey(name)) {
                throw problem("it states a member twice", json.currentTokenLocation());
            }
            members.put(name, readValue(json, json.nextToken()));
        }
    }

    private static Object readValue(JsonParser json, JsonToken value) throws JsonProblem {
        switch (value) {
            case START_OBJECT:
                Map<String, Object> members = new LinkedHashMap<>();
                readMembers(json, members);
                return members;
            case START_ARRAY:
                List<Object> list = new ArrayList<>();
                for (JsonToken next = json.nextToken(); next != JsonToken.END_ARRAY; next = json.nextToken()) {
                    list.add(readValue(json, next));
                }
                return list;
            case VALUE_STRING:
                return json.getString();
            case VALUE_TRUE, VALUE_FALSE:
                return json.getBooleanValue();
            case VALUE_NULL:
                return null;
            default:
                return json.getNumberValue();
        }
    }

    /** Reads the value of a document from its first token to its last one. */
    private interface ValueReader {
        void read(JsonParser json, JsonToken first) throws JsonProblem;
    }

    private static void read(byte[] document, ValueReader reader) throws JsonProblem {
        requireUtf8(document);
        try (JsonParser json = JSON.createParser(ObjectReadContext.empty(), document)) {
            JsonToken first = json.nextToken();
            if (first == null) {
                throw new JsonProblem("it is empty");
            }
            reader.read(json, first);
            if (json.nextToken() != null) {
                throw problem("it goes on after the end of the JSON text", json.currentTokenLocation());
            }
        } catch (StreamConstraintsException e) {
            throw new JsonProblem("it is nested deeper than " + DEEPEST + " levels");
        } catch (JacksonException e) {
            throw problem("it is not well-formed JSON", e.getLocation());
        }
    }

    /** The library also reads UTF-16 and UTF-32, which it recognizes by a zero among the first four bytes. */
    private static void requireUtf8(byte[] document) throws JsonProblem {
        CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder();
        ByteBuffer bytes = ByteBuffer.wrap(document);
        CharBuffer characters = CharBuffer.allocate(8192);
        CoderResult result = CoderResult.OVERFLOW;
        while (result.isOverflow()) {
            result = decoder.decode(bytes, characters.clear(), true);
        }
        boolean zero = false;
        for (int i = 0; i < Math.min(4, document.length); i++) {
            zero |= document[i] == 0;
        }
        if (zero || result.isError()) {
            throw new JsonProblem("it is not encoded in UTF-8");
        }
    }

    private static JsonProblem problem(String what, TokenStreamLocation place) {
        return new JsonProblem(what + ", line " + place.getLineNr() + ", column " + place.getColumnNr());
    }
}
