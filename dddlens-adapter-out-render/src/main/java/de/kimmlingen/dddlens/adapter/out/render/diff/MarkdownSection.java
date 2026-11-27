package de.kimmlingen.dddlens.adapter.out.render.diff;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

/**
 * Section of the report: a heading, optional lines of text and a table whose rows can be shortened to keep the report
 * below its maximum length.
 */
final class MarkdownSection {

    /** Number of rows from which the table is collapsible. */
    static final int COLLAPSE_FROM = 16;

    private final String heading;

    private final String title;

    private final List<String> notes = new ArrayList<>();

    private final String header;

    private final List<String> rows = new ArrayList<>();

    private int shown = -1;

    /**
     * Creates a section.
     *
     * @param heading heading line including the Markdown level, e.g. {@code ### Types}
     * @param title   title in the summary of a collapsible table, e.g. {@code Types}
     * @param columns column headers; none for a section without table
     */
    MarkdownSection(final String heading, final String title, final String... columns) {
        this.heading = heading;
        this.title = title;
        this.header = columns.length == 0 ? null
            : "| " + String.join(" | ", columns) + " |\n|" + "---|".repeat(columns.length) + "\n";
    }

    /**
     * Adds a line of text below the heading.
     *
     * @param note the text
     * @return this section
     */
    MarkdownSection note(final String note) {
        notes.add(note);
        return this;
    }

    /**
     * Adds a row; the cells are escaped.
     *
     * @param cells the cells
     * @return this section
     */
    MarkdownSection row(final String... cells) {
        final StringBuilder row = new StringBuilder("|");
        for (final String cell : cells) {
            row.append(' ').append(escape(cell)).append(" |");
        }
        rows.add(row.toString());
        return this;
    }

    /**
     * Tells whether the section has anything to show.
     *
     * @return {@code true} with notes or rows
     */
    boolean hasContent() {
        return !notes.isEmpty() || !rows.isEmpty();
    }

    /**
     * Returns the number of rows currently shown.
     *
     * @return the rows shown
     */
    int shownRows() {
        return shown < 0 ? rows.size() : shown;
    }

    /**
     * Shows only the first rows.
     *
     * @param count number of rows to show
     */
    void shorten(final int count) {
        shown = Math.max(0, Math.min(count, rows.size()));
    }

    /**
     * Renders the section.
     *
     * @param truncated line naming the left out rows, with {@code {0}} for their number
     * @return the Markdown text, ending with a blank line
     */
    String render(final IntFunction<String> truncated) {
        final StringBuilder text = new StringBuilder(heading).append("\n\n");
        notes.forEach(note -> text.append(note).append("\n\n"));
        if (rows.isEmpty()) {
            return text.toString();
        }
        final boolean collapsed = rows.size() >= COLLAPSE_FROM;
        if (collapsed) {
            text.append("<details><summary>").append(title).append(" (").append(rows.size())
                .append(")</summary>\n\n");
        }
        text.append(header);
        rows.subList(0, shownRows()).forEach(row -> text.append(row).append('\n'));
        text.append('\n');
        if (shownRows() < rows.size()) {
            text.append(truncated.apply(rows.size() - shownRows())).append("\n\n");
        }
        if (collapsed) {
            text.append("</details>\n\n");
        }
        return text.toString();
    }

    private static String escape(final String cell) {
        return cell == null ? "–" : cell.replace("|", "\\|").replace("\n", " ");
    }
}
