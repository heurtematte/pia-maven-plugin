package org.eclipse.csi.pia.mock;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.core.ObjectReadContext;
import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.json.JsonFactory;

/**
 * The checks of PIA for an upload, in its order: contracts/pia-sbom-upload.md, "Mock PIA of the tests". A product whose
 * name begins with {@code unregistered} belongs to no project.
 */
final class PiaRules {
    private static final JsonFactory JSON = JsonFactory.builder()
            .streamReadConstraints(StreamReadConstraints.builder()
                    .maxStringLength(Integer.MAX_VALUE)
                    .build())
            .build();

    private PiaRules() {}

    /** The status and the body of an answer. The status 200 means that the upload is accepted. */
    record Result(int status, String body) {}

    static Result check(Map<String, String> headers, Map<String, Object> fields) {
        if (fields == null) {
            return invalid(List.of(entry("json_invalid", "\"body\",0", "JSON decode error")));
        }
        List<String> wrong = wrongFields(headers, fields);
        String authorization = headers.get("Authorization");
        if (authorization == null) {
            wrong.add(0, entry("missing", "\"header\",\"authorization\"", "Field required"));
            return invalid(wrong);
        }
        if (!authorization.startsWith("Bearer ")) {
            return new Result(401, "{\"detail\":\"Missing or invalid Authorization header\"}");
        }
        String refusal = refusalOf(authorization.substring("Bearer ".length()));
        if (refusal != null) {
            return new Result(401, "{\"detail\":\"" + refusal + "\"}");
        }
        if (!wrong.isEmpty()) {
            return invalid(wrong);
        }
        if (fields.get("product_name").toString().startsWith("unregistered")) {
            return new Result(401, "{\"detail\":\"No product with this name\"}");
        }
        return new Result(200, "");
    }

    private static Result invalid(List<String> entries) {
        return new Result(422, "{\"detail\":[" + String.join(",", entries) + "]}");
    }

    private static String entry(String type, String location, String message) {
        return "{\"type\":\"" + type + "\",\"loc\":[" + location + "],\"msg\":\"" + message + "\"}";
    }

    private static List<String> wrongFields(Map<String, String> headers, Map<String, Object> fields) {
        List<String> wrong = new ArrayList<>();
        if (!headers.getOrDefault("Content-Type", "").startsWith("application/json")) {
            wrong.add(entry("model_attributes_type", "\"body\"", "Input should be a valid dictionary"));
            return wrong;
        }
        for (String name : List.of("product_name", "product_version", "bom")) {
            String location = "\"body\",\"" + name + "\"";
            if (!fields.containsKey(name)) {
                wrong.add(entry("missing", location, "Field required"));
            } else if (!(fields.get(name) instanceof String text)) {
                wrong.add(entry("string_type", location, "Input should be a valid string"));
            } else if (!name.equals("bom") && !isPrintable(text)) {
                wrong.add(entry("value_error", location, "Value error, must be a non-empty printable string"));
            }
        }
        if (fields.containsKey("is_latest") && !(fields.get("is_latest") instanceof Boolean)) {
            wrong.add(entry("bool_type", "\"body\",\"is_latest\"", "Input should be a valid boolean"));
        }
        return wrong;
    }

    /** The rule of {@code str.isprintable()} in Python, for a text that is not empty. */
    private static boolean isPrintable(String text) {
        return !text.isEmpty()
                && text.codePoints()
                        .allMatch(character -> character == ' '
                                || switch (Character.getType(character)) {
                                    case Character.CONTROL,
                                            Character.FORMAT,
                                            Character.SURROGATE,
                                            Character.PRIVATE_USE,
                                            Character.UNASSIGNED,
                                            Character.SPACE_SEPARATOR,
                                            Character.LINE_SEPARATOR,
                                            Character.PARAGRAPH_SEPARATOR -> false;
                                    default -> true;
                                });
    }

    /** Why PIA refuses a token, or {@code null}. The mock does not look at the signature. */
    private static String refusalOf(String token) {
        String[] parts = token.split("\\.", -1);
        Map<String, Object> claims = null;
        if (parts.length == 3) {
            try {
                claims = members(Base64.getUrlDecoder().decode(parts[1]));
            } catch (IllegalArgumentException e) {
                return "Invalid token";
            }
        }
        if (claims == null) {
            return "Invalid token";
        }
        boolean forThisInstallation = MockPia.AUDIENCE.equals(claims.get("aud"))
                || claims.get("aud") instanceof List<?> audiences && audiences.contains(MockPia.AUDIENCE);
        if (!forThisInstallation) {
            return "Invalid audience";
        }
        if (!(claims.get("exp") instanceof Long expires)
                || expires <= Instant.now().getEpochSecond()) {
            return "Token has expired";
        }
        return Tokens.KNOWN_WORKLOAD.equals(claims.get("sub")) ? null : "Unknown workload";
    }

    /**
     * The members of a JSON object: texts, whole numbers, {@code true}, {@code false} and lists of texts. Every other
     * value becomes {@code null}. The result is {@code null} if the content is not exactly one JSON object.
     */
    static Map<String, Object> members(byte[] json) {
        Map<String, Object> members = new LinkedHashMap<>();
        try (JsonParser parser =
                JSON.createParser(ObjectReadContext.empty(), new String(json, StandardCharsets.UTF_8))) {
            if (parser.nextToken() != JsonToken.START_OBJECT) {
                return null;
            }
            while (parser.nextToken() == JsonToken.PROPERTY_NAME) {
                String name = parser.currentName();
                parser.nextToken();
                members.put(name, value(parser));
            }
            return parser.nextToken() == null ? members : null;
        } catch (JacksonException e) {
            return null;
        }
    }

    private static Object value(JsonParser parser) {
        return switch (parser.currentToken()) {
            case VALUE_STRING -> parser.getString();
            case VALUE_NUMBER_INT -> parser.getLongValue();
            case VALUE_TRUE -> true;
            case VALUE_FALSE -> false;
            case START_ARRAY -> {
                List<Object> list = new ArrayList<>();
                while (parser.nextToken() != JsonToken.END_ARRAY) {
                    list.add(value(parser));
                }
                yield list;
            }
            default -> {
                parser.skipChildren();
                yield null;
            }
        };
    }
}
