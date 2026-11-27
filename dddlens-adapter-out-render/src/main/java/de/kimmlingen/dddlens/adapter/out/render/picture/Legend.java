package de.kimmlingen.dddlens.adapter.out.render.picture;

import de.kimmlingen.dddlens.domain.diagram.LegendLayout;
import java.util.List;
import java.util.Objects;

/**
 * Legend of a class diagram: the roles of the boxes, followed by text sections such as layers and modules.
 *
 * @param title      title of the legend
 * @param rolesTitle title of the section of the roles, written when there are further sections
 * @param roles      roles in legend order
 * @param sections   text sections; sections without entries are not written
 * @param layout     arrangement of the sections
 */
public record Legend(String title, String rolesTitle, List<Role> roles, List<Section> sections,
        LegendLayout layout) {

    /** Legend without entries, e.g. when it is switched off. */
    public static final Legend NONE = new Legend("", "", null, null, null);

    /**
     * Role of a box in the legend.
     *
     * @param style      style class
     * @param stereotype stereotype
     */
    public record Role(String style, String stereotype) {

        /**
         * Validates the components.
         *
         * @param style      style class; must not be blank
         * @param stereotype stereotype; must not be blank
         */
        public Role {
            Box.requireText(style, "style");
            Box.requireText(stereotype, "stereotype");
        }
    }

    /**
     * Text section of the legend.
     *
     * @param title   title of the section
     * @param entries entries, e.g. {@code in — Inbound port}
     */
    public record Section(String title, List<String> entries) {

        /**
         * Copies the entries.
         *
         * @param title   title
         * @param entries entries; {@code null} becomes empty
         */
        public Section {
            Objects.requireNonNull(title, "title");
            entries = entries == null ? List.of() : List.copyOf(entries);
        }
    }

    /**
     * Copies the lists and applies the defaults.
     *
     * @param title      title; {@code null} becomes empty
     * @param rolesTitle roles title; {@code null} becomes empty
     * @param roles      roles; {@code null} becomes empty
     * @param sections   sections; {@code null} becomes empty
     * @param layout     arrangement; {@code null} becomes {@link LegendLayout#HORIZONTAL}
     */
    public Legend {
        title = title == null ? "" : title;
        rolesTitle = rolesTitle == null ? "" : rolesTitle;
        roles = roles == null ? List.of() : List.copyOf(roles);
        sections = sections == null ? List.of() : List.copyOf(sections);
        layout = layout == null ? LegendLayout.HORIZONTAL : layout;
    }

    /**
     * Returns the sections with entries.
     *
     * @return the written sections
     */
    public List<Section> writtenSections() {
        return sections.stream().filter(section -> !section.entries().isEmpty()).toList();
    }

    /**
     * Tells whether the legend has anything to show.
     *
     * @return {@code true} without roles and without sections with entries
     */
    public boolean isEmpty() {
        return roles.isEmpty() && writtenSections().isEmpty();
    }

    /**
     * Tells whether the legend is divided into sections: roles and texts, or several texts.
     *
     * @return {@code true} with more than one part
     */
    public boolean divided() {
        return writtenSections().size() + (roles.isEmpty() ? 0 : 1) > 1;
    }
}
