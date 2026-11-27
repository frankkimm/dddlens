package de.kimmlingen.dddlens.domain.documentation;

import java.util.Objects;

/**
 * A cell of a table.
 *
 * @param text the text; an empty literal for an empty cell
 * @param code {@code true} to set the text as code, e.g. a type name
 * @param link target of a link: an anchor of the page ({@code #…}) or a relative path; {@code null} for none
 */
public record Cell(Text text, boolean code, String link) {

    /**
     * Validates the components.
     *
     * @param text text; required
     * @param code code or plain text
     * @param link link or {@code null}
     */
    public Cell {
        Objects.requireNonNull(text, "text");
    }

    /**
     * Creates a cell with plain text.
     *
     * @param literal the text; {@code null} for an empty cell
     * @return the cell
     */
    public static Cell of(final String literal) {
        return new Cell(Text.literal(literal == null ? "" : literal), false, null);
    }

    /**
     * Creates a cell with a fixed text.
     *
     * @param key       key of the text
     * @param arguments its arguments
     * @return the cell
     */
    public static Cell of(final TextKey key, final String... arguments) {
        return new Cell(Text.of(key, arguments), false, null);
    }

    /**
     * Creates a cell set as code; empty for {@code null}.
     *
     * @param literal the code, e.g. a type name
     * @return the cell
     */
    public static Cell code(final String literal) {
        return literal == null || literal.isEmpty() ? of("") : new Cell(Text.literal(literal), true, null);
    }

    /**
     * Returns this cell with a link.
     *
     * @param target anchor or relative path
     * @return the cell
     */
    public Cell linked(final String target) {
        return new Cell(text, code, target);
    }
}
