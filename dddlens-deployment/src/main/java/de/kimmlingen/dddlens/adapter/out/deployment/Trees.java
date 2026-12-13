package de.kimmlingen.dddlens.adapter.out.deployment;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Reads values from the trees of manifests: maps, lists and scalar values.
 */
public final class Trees {

    private Trees() {
    }

    /**
     * Returns the map at a path as texts, sorted by key.
     *
     * @param tree the tree
     * @param keys the path
     * @return the map; empty if missing
     */
    public static Map<String, String> texts(final Object tree, final String... keys) {
        final Map<String, String> result = new TreeMap<>();
        if (YamlDocuments.at(tree, keys) instanceof Map<?, ?> map) {
            map.forEach((key, value) -> {
                if (value != null && !(value instanceof Map<?, ?>) && !(value instanceof List<?>)) {
                    result.put(String.valueOf(key), String.valueOf(value));
                }
            });
        }
        return result;
    }

    /**
     * Returns the keys of the map at a path in their order.
     *
     * @param tree the tree
     * @param keys the path
     * @return the keys; empty if missing
     */
    public static List<String> keys(final Object tree, final String... keys) {
        return YamlDocuments.at(tree, keys) instanceof Map<?, ?> map ? map.keySet().stream().map(String::valueOf)
            .toList() : List.of();
    }

    /**
     * Returns the texts of the list at a path.
     *
     * @param tree the tree
     * @param keys the path
     * @return the texts of the scalar entries
     */
    public static List<String> strings(final Object tree, final String... keys) {
        final List<String> result = new ArrayList<>();
        for (final Object value : YamlDocuments.list(tree, keys)) {
            if (value != null && !(value instanceof Map<?, ?>) && !(value instanceof List<?>)) {
                result.add(String.valueOf(value));
            }
        }
        return result;
    }

    /**
     * Returns the whole number at a path.
     *
     * @param tree the tree
     * @param keys the path
     * @return the number; {@code null} if missing or no number
     */
    public static Integer number(final Object tree, final String... keys) {
        final String text = YamlDocuments.text(tree, keys);
        try {
            return text == null ? null : Integer.valueOf(text.strip());
        } catch (final NumberFormatException e) {
            return null;
        }
    }

    /**
     * Describes labels as {@code key=value}, joined with commas.
     *
     * @param labels the labels
     * @return the text; empty for none
     */
    public static String labels(final Map<String, String> labels) {
        final List<String> parts = new ArrayList<>();
        new TreeMap<>(labels).forEach((key, value) -> parts.add(key + "=" + value));
        return String.join(",", parts);
    }

    /**
     * Copies a map keeping the order.
     *
     * @param first  key
     * @param second value
     * @return a map with one entry, or empty if the value is missing
     */
    public static Map<String, String> entry(final String first, final String second) {
        final Map<String, String> result = new LinkedHashMap<>();
        if (second != null) {
            result.put(first, second);
        }
        return result;
    }
}
