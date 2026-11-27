package de.kimmlingen.dddlens.domain.documentation;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * A section of a page with its blocks and subsections.
 *
 * @param id          the section; {@code null} for a subsection
 * @param anchor      the stable anchor: that of the section, or one formed from the content, e.g.
 *                    {@code aggregate-order}
 * @param title       the heading
 * @param blocks      the blocks
 * @param subsections the subsections
 */
public record Section(SectionId id, String anchor, Text title, List<Block> blocks, List<Section> subsections) {

    private static final Pattern ANCHOR = Pattern.compile("[a-z0-9][a-z0-9-]*");

    /**
     * Validates the components and copies the lists.
     *
     * @param id          section or {@code null}
     * @param anchor      anchor; lower case letters, digits and hyphens
     * @param title       heading; required
     * @param blocks      blocks or {@code null}
     * @param subsections subsections or {@code null}
     */
    public Section {
        Objects.requireNonNull(anchor, "anchor");
        Objects.requireNonNull(title, "title");
        if (!ANCHOR.matcher(anchor).matches()) {
            throw new IllegalArgumentException("Invalid anchor: " + anchor);
        }
        blocks = blocks == null ? List.of() : List.copyOf(blocks);
        subsections = subsections == null ? List.of() : List.copyOf(subsections);
    }

    /**
     * Creates a section, or nothing when it has neither blocks nor subsections: an empty section is not shown.
     *
     * @param id          the section
     * @param blocks      its blocks
     * @param subsections its subsections
     * @return the section, empty without content
     */
    public static Optional<Section> of(final SectionId id, final List<Block> blocks,
            final List<Section> subsections) {
        return blocks.isEmpty() && subsections.isEmpty() ? Optional.empty()
            : Optional.of(new Section(id, id.anchor(), Text.of(id.title()), blocks, subsections));
    }

    /**
     * Creates a subsection, or nothing without content.
     *
     * @param anchor      its anchor, formed from the content by {@link #anchorOf(String, String)}
     * @param title       its heading
     * @param blocks      its blocks
     * @param subsections its subsections
     * @return the subsection, empty without content
     */
    public static Optional<Section> sub(final String anchor, final Text title, final List<Block> blocks,
            final List<Section> subsections) {
        return blocks.isEmpty() && subsections.isEmpty() ? Optional.empty()
            : Optional.of(new Section(null, anchor, title, blocks, subsections));
    }

    /**
     * Forms an anchor from a prefix and a name: lower case, every other character a hyphen, e.g.
     * {@code aggregate-order-line}.
     *
     * @param prefix the prefix, e.g. {@code aggregate}
     * @param name   the name
     * @return the anchor
     */
    public static String anchorOf(final String prefix, final String name) {
        final String cleaned = name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "-")
            .replaceAll("^-+|-+$", "");
        return prefix + "-" + (cleaned.isEmpty() ? "x" : cleaned);
    }
}
