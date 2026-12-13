package de.kimmlingen.dddlens.spi.deployment;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * One rendered resource as written in its manifest.
 *
 * @param apiVersion version of the interface, e.g. {@code apps/v1}
 * @param kind       kind, e.g. {@code Deployment}
 * @param name       name
 * @param namespace  namespace; {@code null} if not written
 * @param content    the whole manifest as a tree of maps, lists and scalar values
 * @param template   path of the template inside the chart it comes from; {@code null} if unknown
 */
public record ResourceDocument(String apiVersion, String kind, String name, String namespace,
        Map<String, Object> content, String template) {

    /**
     * Validates.
     *
     * @param apiVersion {@code null} becomes empty
     * @param kind       not blank
     * @param name       {@code null} becomes empty
     * @param namespace  namespace or {@code null}
     * @param content    {@code null} becomes empty
     * @param template   template or {@code null}
     */
    public ResourceDocument {
        if (kind == null || kind.isBlank()) {
            throw new IllegalArgumentException("a resource needs a kind");
        }
        apiVersion = apiVersion == null ? "" : apiVersion;
        name = name == null ? "" : name;
        content = content == null ? Map.of() : content;
    }

    /**
     * The group of the interface, e.g. {@code apps}; empty for the core group.
     *
     * @return the group
     */
    public String apiGroup() {
        final int slash = apiVersion.indexOf('/');
        return slash < 0 ? "" : apiVersion.substring(0, slash);
    }

    /**
     * A value below the content, e.g. {@code at("spec", "replicas")}.
     *
     * @param path keys of maps, or indexes of lists as text
     * @return the value; {@code null} if missing
     */
    public Object at(final String... path) {
        return at(content, path);
    }

    /**
     * A value below a tree.
     *
     * @param tree tree of maps and lists
     * @param path keys of maps, or indexes of lists as text
     * @return the value; {@code null} if missing
     */
    public static Object at(final Object tree, final String... path) {
        Object current = tree;
        for (final String key : Objects.requireNonNull(path, "path")) {
            if (current instanceof Map<?, ?> map) {
                current = map.get(key);
            } else if (current instanceof List<?> list && key.chars().allMatch(Character::isDigit)
                && Integer.parseInt(key) < list.size()) {
                current = list.get(Integer.parseInt(key));
            } else {
                return null;
            }
        }
        return current;
    }
}
