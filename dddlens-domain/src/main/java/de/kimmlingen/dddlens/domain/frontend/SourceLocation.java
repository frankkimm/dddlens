package de.kimmlingen.dddlens.domain.frontend;

import java.util.Objects;

/**
 * A place in the sources of a frontend.
 *
 * @param file path of the file relative to the frontend
 * @param line line, starting at 1; {@code 0} if unknown
 */
public record SourceLocation(String file, int line) {

    /**
     * Validates the place.
     *
     * @param file not {@code null}
     * @param line not negative
     */
    public SourceLocation {
        Objects.requireNonNull(file, "file");
        if (line < 0) {
            throw new IllegalArgumentException("line must not be negative");
        }
        file = file.replace('\\', '/');
    }

    @Override
    public String toString() {
        return line == 0 ? file : file + ":" + line;
    }
}
