package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.error.DddlensException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Tolerant access to the JSON tree of an export: missing fields become {@code null} or empty, unknown fields are
 * ignored.
 */
final class JsonTree {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private JsonTree() {
    }

    /**
     * Parses an export and checks its format version.
     *
     * @param json      content
     * @param label     name of the state for messages
     * @param supported highest format version known
     * @return the root object
     * @throws DddlensException with {@link DddlensException#INVALID_INPUT} if the content is no JSON object or has a
     *     newer format version
     */
    static JsonNode parse(final String json, final String label, final int supported) {
        final JsonNode root;
        try {
            root = MAPPER.readTree(json);
        } catch (final JsonProcessingException e) {
            throw new DddlensException(DddlensException.INVALID_INPUT, label + ": no valid JSON ("
                + e.getOriginalMessage() + ")", e);
        }
        if (root == null || !root.isObject()) {
            throw new DddlensException(DddlensException.INVALID_INPUT, label + ": no JSON object");
        }
        final int version = root.path("formatVersion").asInt(0);
        if (version < 1) {
            throw new DddlensException(DddlensException.INVALID_INPUT, label + ": no format version");
        }
        if (version > supported) {
            throw new DddlensException(DddlensException.INVALID_INPUT, label + ": format version " + version
                + " is newer than the supported format version " + supported);
        }
        return root;
    }

    /**
     * Returns a text field.
     *
     * @param node  object
     * @param field field name
     * @return the text; {@code null} if missing or {@code null}
     */
    static String text(final JsonNode node, final String field) {
        final JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    /**
     * Maps the elements of an array field.
     *
     * @param node    object
     * @param field   field name
     * @param element mapping of an element
     * @param <T>     type of the elements
     * @return the elements; empty if the field is missing or no array
     */
    static <T> List<T> list(final JsonNode node, final String field, final Function<JsonNode, T> element) {
        final JsonNode array = node.get(field);
        final List<T> result = new ArrayList<>();
        if (array != null && array.isArray()) {
            array.forEach(item -> result.add(element.apply(item)));
        }
        return result;
    }

    /**
     * Returns the texts of an array field.
     *
     * @param node  object
     * @param field field name
     * @return the texts; empty if the field is missing
     */
    static List<String> texts(final JsonNode node, final String field) {
        return list(node, field, JsonNode::asText);
    }
}
