package de.kimmlingen.dddlens.domain.system;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * HTTP path in a form that can be compared: one leading slash, no double or trailing slashes, and every path
 * parameter such as {@code {id}} or {@code {id: [0-9]+}} written as {@code {}}. Upper and lower case are kept.
 *
 * @param normalized the normalized path, at least {@code /}
 */
public record PathTemplate(String normalized) {

    /**
     * Validates the normalized path.
     *
     * @param normalized normalized path, starting with a slash
     */
    public PathTemplate {
        Objects.requireNonNull(normalized, "normalized");
        if (!normalized.startsWith("/")) {
            throw new IllegalArgumentException("a normalized path starts with a slash: " + normalized);
        }
    }

    /**
     * Normalizes a declared path.
     *
     * @param path the path; {@code null} or empty stands for {@code /}
     * @return the template
     */
    public static PathTemplate of(final String path) {
        return of(null, path);
    }

    /**
     * Normalizes a declared path below a prefix.
     *
     * @param prefix prefix such as {@code /api}, or {@code null}
     * @param path   the path
     * @return the template
     */
    public static PathTemplate of(final String prefix, final String path) {
        final List<String> segments = new ArrayList<>();
        addSegments(prefix, segments);
        addSegments(path, segments);
        return new PathTemplate("/" + String.join("/", segments));
    }

    private static void addSegments(final String path, final List<String> segments) {
        if (path == null) {
            return;
        }
        int depth = 0;
        final StringBuilder segment = new StringBuilder();
        for (final char character : path.strip().toCharArray()) {
            if (character == '{') {
                depth++;
            } else if (character == '}') {
                depth = Math.max(0, depth - 1);
            }
            if (character == '/' && depth == 0) {
                add(segment, segments);
            } else {
                segment.append(character);
            }
        }
        add(segment, segments);
    }

    private static void add(final StringBuilder segment, final List<String> segments) {
        final String text = segment.toString().strip();
        segment.setLength(0);
        if (text.isEmpty()) {
            return;
        }
        segments.add(text.startsWith("{") && text.endsWith("}") ? "{}" : text);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public String toString() {
        return normalized;
    }
}
