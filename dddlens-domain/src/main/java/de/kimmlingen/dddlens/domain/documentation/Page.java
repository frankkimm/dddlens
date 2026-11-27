package de.kimmlingen.dddlens.domain.documentation;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * A page: the architecture page of an application or the overview page of a system.
 *
 * @param id       file name without extension
 * @param title    the title
 * @param header   where the page comes from
 * @param sections the sections in their fixed order
 */
public record Page(String id, Text title, PageHeader header, List<Section> sections) {

    private static final Pattern ID = Pattern.compile("[A-Za-z0-9._-]+");

    /**
     * Validates the file name and that the anchors of all sections are unique, and copies the sections.
     *
     * @param id       file name without extension; letters, digits, dot, hyphen and underscore
     * @param title    title; required
     * @param header   origin; required
     * @param sections sections or {@code null}
     */
    public Page {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(header, "header");
        if (!ID.matcher(id).matches()) {
            throw new IllegalArgumentException("Invalid page name: " + id);
        }
        sections = sections == null ? List.of() : List.copyOf(sections);
        final Set<String> anchors = new HashSet<>();
        for (final String anchor : anchors(sections)) {
            if (!anchors.add(anchor)) {
                throw new IllegalArgumentException("Anchor used twice on page " + id + ": " + anchor);
            }
        }
    }

    /**
     * Returns the sections with a heading of the page in the table of contents: the top-level sections.
     *
     * @return their identifiers
     */
    public List<SectionId> contents() {
        return sections.stream().map(Section::id).filter(Objects::nonNull).toList();
    }

    private static List<String> anchors(final List<Section> sections) {
        final List<String> anchors = new ArrayList<>();
        for (final Section section : sections) {
            anchors.add(section.anchor());
            anchors.addAll(anchors(section.subsections()));
        }
        return anchors;
    }
}
