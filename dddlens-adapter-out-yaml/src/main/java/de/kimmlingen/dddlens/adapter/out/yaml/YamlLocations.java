package de.kimmlingen.dddlens.adapter.out.yaml;

import com.fasterxml.jackson.core.JsonLocation;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Positions of the entries of a top-level list in a YAML file, for messages that name line and column.
 */
final class YamlLocations {

    private static final Pattern DUPLICATE = Pattern.compile("Duplicate field '(.*)'");

    private YamlLocations() {
    }

    /**
     * A factory for the files of dddlens that rejects a key given twice in the same mapping, instead of taking the
     * last value without a word.
     *
     * @return the factory
     */
    static YAMLFactory strictFactory() {
        return YAMLFactory.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build();
    }

    /**
     * The reason of a parse error in words of the file: an unknown or a repeated key, or the message of the parser.
     *
     * @param e the error
     * @return the reason
     */
    static String reason(final JsonProcessingException e) {
        if (e instanceof UnrecognizedPropertyException unknown) {
            return "unknown key '" + unknown.getPropertyName() + "'";
        }
        final String message = e.getOriginalMessage();
        final Matcher duplicate = message == null ? null : DUPLICATE.matcher(message);
        return duplicate != null && duplicate.find() ? "key '" + duplicate.group(1)
            + "' is given twice in the same section; only one value counts" : message;
    }

    /**
     * Finds the start of every object in a top-level list.
     *
     * @param mapper the YAML mapper
     * @param text   content of the file
     * @param key    name of the top-level list, e.g. {@code partitions}
     * @return the positions in the order of the entries; empty if the text cannot be parsed
     */
    static List<JsonLocation> entries(final ObjectMapper mapper, final String text, final String key) {
        final List<JsonLocation> locations = new ArrayList<>();
        try (JsonParser parser = mapper.getFactory().createParser(text)) {
            int depth = 0;
            boolean inList = false;
            String field = null;
            for (JsonToken token = parser.nextToken(); token != null; token = parser.nextToken()) {
                switch (token) {
                    case FIELD_NAME -> field = parser.currentName();
                    case START_OBJECT, START_ARRAY -> {
                        if (inList && depth == 2 && token == JsonToken.START_OBJECT) {
                            locations.add(parser.currentTokenLocation());
                        }
                        if (depth == 1 && token == JsonToken.START_ARRAY && key.equals(field)) {
                            inList = true;
                        }
                        depth++;
                    }
                    case END_OBJECT, END_ARRAY -> {
                        depth--;
                        if (depth == 1) {
                            inList = false;
                        }
                    }
                    default -> {
                    }
                }
            }
        } catch (final IOException e) {
            return List.of();
        }
        return locations;
    }

    /**
     * Finds the value of a key path of nested objects, e.g. {@code output}, {@code svg}, {@code layout}.
     *
     * @param mapper the YAML mapper
     * @param text   content of the file
     * @param path   keys from the top level down
     * @return e.g. {@code line 3, column 5}; empty if the path does not exist or the text cannot be parsed
     */
    static String valuePosition(final ObjectMapper mapper, final String text, final String... path) {
        final List<String> wanted = List.of(path);
        try (JsonParser parser = mapper.getFactory().createParser(text)) {
            final List<String> keys = new ArrayList<>();
            // Per open container: -1 for an object, otherwise the index of the next element of the list.
            final Deque<int[]> containers = new ArrayDeque<>();
            String field = null;
            for (JsonToken token = parser.nextToken(); token != null; token = parser.nextToken()) {
                if (token == JsonToken.FIELD_NAME) {
                    field = parser.currentName();
                    continue;
                }
                if (token.isStructEnd()) {
                    containers.pop();
                    if (!keys.isEmpty() && keys.size() >= containers.size()) {
                        keys.removeLast();
                    }
                    continue;
                }
                final int[] container = containers.peek();
                final String key = container != null && container[0] >= 0 ? "[" + container[0]++ + "]" : field;
                if (container != null) {
                    keys.add(key);
                    if (keys.equals(wanted)) {
                        final JsonLocation location = parser.currentTokenLocation();
                        return "line " + location.getLineNr() + ", column " + location.getColumnNr();
                    }
                    if (!token.isStructStart()) {
                        keys.removeLast();
                    }
                }
                if (token.isStructStart()) {
                    containers.push(new int[] {token == JsonToken.START_ARRAY ? 0 : -1});
                }
            }
        } catch (final IOException e) {
            return "";
        }
        return "";
    }

    /**
     * Describes the position of an entry.
     *
     * @param locations positions of the entries
     * @param index     index of the entry
     * @return e.g. {@code line 3, column 5}; empty if unknown
     */
    static String position(final List<JsonLocation> locations, final int index) {
        if (index >= locations.size()) {
            return "";
        }
        final JsonLocation location = locations.get(index);
        return "line " + location.getLineNr() + ", column " + location.getColumnNr();
    }
}
