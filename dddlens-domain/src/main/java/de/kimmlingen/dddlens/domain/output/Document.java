package de.kimmlingen.dddlens.domain.output;

import java.util.Objects;

/**
 * Named text content that a run writes into the output directory, e.g. the assignment report or the model export.
 *
 * @param fileName file name relative to the output directory, with {@code /} as separator
 * @param content  the content
 */
public record Document(String fileName, String content) {

    /**
     * Validates the components.
     *
     * @param fileName relative file name; must not be blank, absolute or leave the output directory
     * @param content  the content; must not be {@code null}
     */
    public Document {
        Objects.requireNonNull(fileName, "fileName");
        Objects.requireNonNull(content, "content");
        if (fileName.isBlank()) {
            throw new IllegalArgumentException("fileName must not be blank");
        }
        if (fileName.startsWith("/") || fileName.contains("\\") || fileName.contains(":")) {
            throw new IllegalArgumentException("fileName must be relative with a slash as separator: " + fileName);
        }
        for (final String segment : fileName.split("/", -1)) {
            if (segment.isEmpty() || "..".equals(segment) || ".".equals(segment)) {
                throw new IllegalArgumentException("fileName must not leave the output directory: " + fileName);
            }
        }
    }
}
