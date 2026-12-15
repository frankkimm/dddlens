package de.kimmlingen.dddlens.domain.documentation;

import java.util.List;
import java.util.Objects;

/**
 * A cell of a table.
 *
 * @param text   the text; an empty literal for an empty cell
 * @param code   {@code true} to set the text as code, e.g. a type name
 * @param link   target of a link: an anchor of the page ({@code #…}) or a relative path; {@code null} for none
 * @param anchor anchor of the cell itself, so that links can point at its row; {@code null} for none
 * @param more   further parts shown after this one in the same cell, separated, each with its own text and link,
 *               e.g. several links of one entry; empty for a cell of one part
 * @param color  a color the cell shows as a swatch before its text, as {@code #RRGGBB}, e.g. the color of a system;
 *               {@code null} for none. Formats without colors show the text only
 */
public record Cell(Text text, boolean code, String link, String anchor, List<Cell> more, String color) {

    /**
     * Validates the components.
     *
     * @param text   text; required
     * @param code   code or plain text
     * @param link   link or {@code null}
     * @param anchor anchor or {@code null}
     * @param more   further parts; {@code null} becomes empty
     * @param color  {@code #RRGGBB} or {@code null}; anything else is rejected
     */
    public Cell {
        Objects.requireNonNull(text, "text");
        more = more == null ? List.of() : List.copyOf(more);
        if (color != null && !color.matches("#[0-9A-Fa-f]{6}")) {
            throw new IllegalArgumentException("a color of a cell is #RRGGBB: " + color);
        }
    }

    /**
     * Creates a cell without color.
     *
     * @param text   text; required
     * @param code   code or plain text
     * @param link   link or {@code null}
     * @param anchor anchor or {@code null}
     * @param more   further parts; {@code null} becomes empty
     */
    public Cell(final Text text, final boolean code, final String link, final String anchor, final List<Cell> more) {
        this(text, code, link, anchor, more, null);
    }

    /**
     * Creates a cell of one part.
     *
     * @param text   text; required
     * @param code   code or plain text
     * @param link   link or {@code null}
     * @param anchor anchor or {@code null}
     */
    public Cell(final Text text, final boolean code, final String link, final String anchor) {
        this(text, code, link, anchor, List.of());
    }

    /**
     * Creates a cell without an anchor of its own.
     *
     * @param text text; required
     * @param code code or plain text
     * @param link link or {@code null}
     */
    public Cell(final Text text, final boolean code, final String link) {
        this(text, code, link, null, List.of());
    }

    /**
     * Creates a cell of several parts shown one after the other, e.g. several links.
     *
     * @param parts the parts; their own further parts are ignored
     * @return the cell; empty without parts
     */
    public static Cell joined(final List<Cell> parts) {
        if (parts == null || parts.isEmpty()) {
            return of("");
        }
        final Cell first = parts.getFirst();
        return new Cell(first.text(), first.code(), first.link(), first.anchor(), parts.subList(1, parts.size())
            .stream().map(part -> new Cell(part.text(), part.code(), part.link(), part.anchor(), List.of(),
                part.color())).toList(), first.color());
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
     * Creates a cell that shows a color as swatch and its value as code, e.g. the color of a system.
     *
     * @param hex the color, {@code #RRGGBB}
     * @return the cell
     */
    public static Cell color(final String hex) {
        return new Cell(Text.literal(hex), true, null, null, List.of(), hex);
    }

    /**
     * Returns this cell with a link.
     *
     * @param target anchor or relative path
     * @return the cell
     */
    public Cell linked(final String target) {
        return new Cell(text, code, target, anchor, more, color);
    }

    /**
     * Returns this cell with an anchor of its own, e.g. for the row of a step of a process.
     *
     * @param target the anchor, lower case letters, digits and hyphens
     * @return the cell
     */
    public Cell anchored(final String target) {
        return new Cell(text, code, link, target, more, color);
    }
}
