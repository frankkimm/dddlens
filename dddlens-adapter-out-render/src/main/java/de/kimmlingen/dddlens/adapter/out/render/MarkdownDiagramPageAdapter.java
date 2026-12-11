package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.diagrams.model.PageEntry;
import de.kimmlingen.dddlens.application.diagrams.port.out.DiagramPagePort;
import de.kimmlingen.dddlens.domain.output.Document;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Writes the diagram page as Markdown, readable on GitHub and in IDEs: title, versions, table of contents and one
 * section per group of diagrams, each diagram with its image and a link to the text it was rendered from.
 *
 * <p>Headings and anchors are unique: a title that occurs more than once is numbered, and anchors follow the rules
 * GitHub uses for headings, so that the links of the table of contents work there.
 */
public class MarkdownDiagramPageAdapter implements DiagramPagePort {

    /**
     * {@inheritDoc}.
     */
    @Override
    public Document page(final String fileName, final String title, final String subtitle, final String missing,
            final List<PageEntry> entries) {
        final Anchors anchors = new Anchors();
        // The title is a heading as well; its anchor must not be taken by a section.
        anchors.of(title);
        final Map<String, List<PageEntry>> sections = new LinkedHashMap<>();
        entries.forEach(entry -> sections.computeIfAbsent(entry.section(), key -> new ArrayList<>()).add(entry));
        final Map<String, Integer> titles = new HashMap<>();
        entries.forEach(entry -> titles.merge(entry.section() + "\n" + entry.title(), 1, Integer::sum));

        final StringBuilder contents = new StringBuilder();
        final StringBuilder body = new StringBuilder();
        for (final Map.Entry<String, List<PageEntry>> section : sections.entrySet()) {
            final boolean headed = !section.getKey().isEmpty();
            if (headed) {
                final String anchor = anchors.of(section.getKey());
                contents.append("- [").append(text(section.getKey())).append("](#").append(anchor).append(")\n");
                body.append("\n## ").append(section.getKey()).append('\n');
            }
            final Map<String, Integer> numbers = new HashMap<>();
            for (final PageEntry entry : section.getValue()) {
                final String key = entry.section() + "\n" + entry.title();
                final String heading = titles.get(key) > 1
                    ? entry.title() + " (" + numbers.merge(key, 1, Integer::sum) + ")" : entry.title();
                final String anchor = anchors.of(heading);
                contents.append(headed ? "  " : "").append("- [").append(text(heading)).append("](#").append(anchor)
                    .append(")\n");
                body.append('\n').append(headed ? "### " : "## ").append(heading).append("\n\n");
                if (entry.image() == null) {
                    body.append(missing).append('\n');
                } else {
                    final String image = path(entry.image());
                    body.append("[![").append(text(heading)).append("](").append(image).append(")](").append(image)
                        .append(")\n");
                }
                if (entry.source() != null) {
                    body.append("\n[").append(entry.sourceLabel()).append("](").append(path(entry.source()))
                        .append(")\n");
                }
            }
        }
        final StringBuilder page = new StringBuilder("# ").append(title).append("\n\n");
        if (!subtitle.isEmpty()) {
            page.append(subtitle).append("\n\n");
        }
        page.append(contents).append(body);
        return new Document(fileName, page.toString());
    }

    /** Escapes the text of a link. */
    private static String text(final String text) {
        return text.replace("\\", "\\\\").replace("[", "\\[").replace("]", "\\]");
    }

    /** Encodes the characters of a path that end a Markdown link. */
    private static String path(final String path) {
        return path.replace(" ", "%20").replace("(", "%28").replace(")", "%29");
    }

    /**
     * Anchors of the headings of one page as GitHub forms them: lower case, without punctuation, spaces as hyphens,
     * a repeated anchor with a number.
     */
    static final class Anchors {

        private final Map<String, Integer> used = new HashMap<>();

        /**
         * Returns the anchor of the next heading.
         *
         * @param heading text of the heading
         * @return the unique anchor
         */
        String of(final String heading) {
            final StringBuilder anchor = new StringBuilder();
            heading.toLowerCase(Locale.ROOT).codePoints().forEach(c -> {
                if (Character.isLetterOrDigit(c) || c == '-' || c == '_') {
                    anchor.appendCodePoint(c);
                } else if (c == ' ') {
                    anchor.append('-');
                }
            });
            final String base = anchor.toString();
            final int count = used.merge(base, 1, Integer::sum);
            return count == 1 ? base : base + "-" + (count - 1);
        }
    }
}
