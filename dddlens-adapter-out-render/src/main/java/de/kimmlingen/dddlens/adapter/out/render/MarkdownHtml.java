package de.kimmlingen.dddlens.adapter.out.render;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns the Markdown of the reports of dddlens into an HTML page for the browser. It knows only what the reports
 * use: headings, tables with alignment, lists, paragraphs, inline code, bold text and links.
 */
public final class MarkdownHtml {

    private static final Pattern HEADING = Pattern.compile("^(#{1,6}) (.*)$");

    private static final Pattern INLINE = Pattern.compile("`([^`]*)`|\\*\\*(.+?)\\*\\*|\\[([^\\]]+)\\]\\(([^)]+)\\)");

    private MarkdownHtml() {
    }

    /**
     * Returns the page of a Markdown text; its first top-level heading becomes the title of the page.
     *
     * @param markdown the Markdown text
     * @param language language of the page
     * @param back     text of the link back to the overview {@code index.html}
     * @return the HTML page
     */
    static String page(final String markdown, final String language, final String back) {
        return page(markdown, language, back, "index.html");
    }

    /**
     * Returns the page of a Markdown text with a link back to a page of choice.
     *
     * @param markdown   the Markdown text
     * @param language   language of the page
     * @param back       text of the link back
     * @param backTarget relative address of the page the link leads back to
     * @return the HTML page
     */
    public static String page(final String markdown, final String language, final String back,
            final String backTarget) {
        final List<String> lines = markdown.replace("\r\n", "\n").lines().toList();
        String title = "";
        final StringBuilder body = new StringBuilder("<p><a href=\"").append(HtmlPages.escapeHtml(backTarget))
            .append("\">").append(HtmlPages.escapeHtml(back)).append("</a></p>\n");
        int index = 0;
        while (index < lines.size()) {
            final String line = lines.get(index);
            final Matcher heading = HEADING.matcher(line);
            if (line.isBlank()) {
                index++;
            } else if (heading.matches()) {
                final int level = heading.group(1).length();
                if (level == 1 && title.isEmpty()) {
                    title = heading.group(2).strip();
                } else {
                    body.append("<h").append(level).append('>').append(inline(heading.group(2).strip()))
                        .append("</h").append(level).append(">\n");
                }
                index++;
            } else if (line.startsWith("|")) {
                final List<String> rows = new ArrayList<>();
                while (index < lines.size() && lines.get(index).startsWith("|")) {
                    rows.add(lines.get(index++));
                }
                body.append(table(rows));
            } else if (line.startsWith("- ")) {
                body.append("<ul>\n");
                while (index < lines.size() && lines.get(index).startsWith("- ")) {
                    body.append("<li>").append(inline(lines.get(index++).substring(2))).append("</li>\n");
                }
                body.append("</ul>\n");
            } else {
                final List<String> paragraph = new ArrayList<>();
                while (index < lines.size() && !lines.get(index).isBlank() && !lines.get(index).startsWith("|")
                    && !lines.get(index).startsWith("- ") && !HEADING.matcher(lines.get(index)).matches()) {
                    paragraph.add(inline(lines.get(index++).strip()));
                }
                body.append("<p>").append(String.join("\n", paragraph)).append("</p>\n");
            }
        }
        return HtmlPages.document(title, body.toString(), language);
    }

    private static String table(final List<String> rows) {
        final List<String> header = cells(rows.getFirst());
        final List<String> alignments = rows.size() > 1 && rows.get(1).matches("\\|[\\s:|-]+\\|?")
            ? cells(rows.get(1)) : List.of();
        final StringBuilder table = new StringBuilder("<table>\n<tr>");
        for (int column = 0; column < header.size(); column++) {
            table.append("<th").append(align(alignments, column)).append('>').append(inline(header.get(column)))
                .append("</th>");
        }
        table.append("</tr>\n");
        for (final String row : rows.subList(alignments.isEmpty() ? 1 : 2, rows.size())) {
            final List<String> cells = cells(row);
            table.append("<tr>");
            for (int column = 0; column < cells.size(); column++) {
                table.append("<td").append(align(alignments, column)).append('>').append(inline(cells.get(column)))
                    .append("</td>");
            }
            table.append("</tr>\n");
        }
        return table.append("</table>\n").toString();
    }

    private static String align(final List<String> alignments, final int column) {
        if (column >= alignments.size()) {
            return "";
        }
        final String alignment = alignments.get(column);
        return alignment.endsWith(":") && alignment.startsWith(":") ? " style=\"text-align: center\""
            : alignment.endsWith(":") ? " style=\"text-align: right\"" : "";
    }

    /** Splits a table row at the pipes that are not escaped; the outer pipes start and end the row. */
    private static List<String> cells(final String row) {
        final List<String> cells = new ArrayList<>();
        final StringBuilder cell = new StringBuilder();
        final String inner = row.strip();
        final int end = inner.endsWith("|") && !inner.endsWith("\\|") ? inner.length() - 1 : inner.length();
        for (int index = 1; index < end; index++) {
            final char c = inner.charAt(index);
            if (c == '\\' && index + 1 < end && inner.charAt(index + 1) == '|') {
                cell.append('|');
                index++;
            } else if (c == '|') {
                cells.add(cell.toString().strip());
                cell.setLength(0);
            } else {
                cell.append(c);
            }
        }
        cells.add(cell.toString().strip());
        return cells;
    }

    /** Escapes the text and turns inline code, bold text and links into HTML. */
    private static String inline(final String text) {
        final StringBuilder html = new StringBuilder();
        final Matcher matcher = INLINE.matcher(text);
        int position = 0;
        while (matcher.find()) {
            html.append(HtmlPages.escapeHtml(text.substring(position, matcher.start())));
            if (matcher.group(1) != null) {
                html.append("<code>").append(HtmlPages.escapeHtml(matcher.group(1))).append("</code>");
            } else if (matcher.group(2) != null) {
                html.append("<strong>").append(HtmlPages.escapeHtml(matcher.group(2))).append("</strong>");
            } else {
                html.append("<a href=\"").append(HtmlPages.escapeHtml(matcher.group(4))).append("\">")
                    .append(HtmlPages.escapeHtml(matcher.group(3))).append("</a>");
            }
            position = matcher.end();
        }
        return html.append(HtmlPages.escapeHtml(text.substring(position))).toString();
    }
}
