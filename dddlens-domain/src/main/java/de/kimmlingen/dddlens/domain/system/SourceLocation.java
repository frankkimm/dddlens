package de.kimmlingen.dddlens.domain.system;

/**
 * Position of a declaration in the workspace file.
 *
 * @param line   line, starting at 1
 * @param column column, starting at 1
 */
public record SourceLocation(int line, int column) {

    /**
     * Validates the position.
     *
     * @param line   line, at least 1
     * @param column column, at least 1
     */
    public SourceLocation {
        if (line < 1 || column < 1) {
            throw new IllegalArgumentException("line and column start at 1");
        }
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public String toString() {
        return "line " + line + ", column " + column;
    }
}
