package de.kimmlingen.dddlens.adapter.out.deployment;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Splits a YAML file into its documents, each as a tree of maps, lists and scalar values, with the line it starts at.
 */
public final class YamlDocuments {

    private static final Pattern SEPARATOR = Pattern.compile("^---\\s*(#.*)?$");

    private static final ObjectMapper MAPPER = new ObjectMapper(new YAMLFactory());

    private YamlDocuments() {
    }

    /**
     * Reads the documents of a text.
     *
     * @param text the YAML text
     * @return the documents that are maps; empty or unreadable documents are left out
     */
    public static List<Document> read(final String text) {
        final List<Document> result = new ArrayList<>();
        final StringBuilder current = new StringBuilder();
        int start = 0;
        int line = 0;
        for (final String row : (text == null ? "" : text).split("\\R", -1)) {
            line++;
            if (SEPARATOR.matcher(row).matches()) {
                add(result, current.toString(), start);
                current.setLength(0);
                start = 0;
                continue;
            }
            if (start == 0 && !row.isBlank() && !row.stripLeading().startsWith("#")) {
                start = line;
            }
            current.append(row).append('\n');
        }
        add(result, current.toString(), start);
        return result;
    }

    @SuppressWarnings("unchecked")
    private static void add(final List<Document> result, final String text, final int line) {
        if (line == 0) {
            return;
        }
        try {
            final Object content = MAPPER.readValue(text, Object.class);
            if (content instanceof Map<?, ?> map && !map.isEmpty()) {
                result.add(new Document(new LinkedHashMap<>((Map<String, Object>) map), line));
            }
        } catch (final JsonProcessingException e) {
            // a document YAML cannot read is no definition
        }
    }

    /**
     * Returns the value at a path of keys.
     *
     * @param tree the tree
     * @param keys the keys
     * @return the value; {@code null} if a key is missing
     */
    public static Object at(final Object tree, final String... keys) {
        Object current = tree;
        for (final String key : keys) {
            if (!(current instanceof Map<?, ?> map)) {
                return null;
            }
            current = map.get(key);
        }
        return current;
    }

    /**
     * Returns the text at a path of keys.
     *
     * @param tree the tree
     * @param keys the keys
     * @return the text; {@code null} if missing or no scalar value
     */
    public static String text(final Object tree, final String... keys) {
        final Object value = at(tree, keys);
        return value instanceof Map<?, ?> || value instanceof List<?> || value == null ? null : String.valueOf(value);
    }

    /**
     * Returns the list at a path of keys.
     *
     * @param tree the tree
     * @param keys the keys
     * @return the list; empty if missing or no list
     */
    public static List<?> list(final Object tree, final String... keys) {
        return at(tree, keys) instanceof List<?> list ? list : List.of();
    }

    /**
     * One document.
     *
     * @param content the tree
     * @param line    line its content starts at, from 1
     */
    public record Document(Map<String, Object> content, int line) {
    }
}
