package de.kimmlingen.dddlens.adapter.out.render.picture;

import java.util.List;
import java.util.Objects;

/**
 * Box of a class diagram: a type with its role, its name and its compartments.
 *
 * @param id           unique key in the diagram, usually the binary class name
 * @param name         displayed name
 * @param style        style class of the role, e.g. {@code AS}; decides colour and emphasis
 * @param stereotype   stereotype without angle brackets, e.g. {@code ApplicationService}
 * @param compartments lines of the compartments, e.g. fields and methods; trailing empty compartments are not
 *                     written
 * @param mark         abbreviation of layer, module or part in front of the name; empty for none
 * @param origin       qualified name of the type, written as marker comment above the box; empty for none
 */
public record Box(String id, String name, String style, String stereotype, List<List<String>> compartments,
        String mark, String origin) implements Item {

    /**
     * Validates the components and copies the compartments.
     *
     * @param id           key; must not be blank
     * @param name         name; must not be blank
     * @param style        style class; must not be blank
     * @param stereotype   stereotype; must not be blank
     * @param compartments compartments; {@code null} becomes none
     * @param mark         abbreviation; {@code null} becomes empty
     * @param origin       marker; {@code null} becomes empty
     */
    public Box {
        requireText(id, "id");
        requireText(name, "name");
        requireText(style, "style");
        requireText(stereotype, "stereotype");
        compartments = compartments == null ? List.of() : compartments.stream().map(List::copyOf).toList();
        mark = mark == null ? "" : mark;
        origin = origin == null ? "" : origin;
    }

    /**
     * Creates a box without abbreviation and marker.
     *
     * @param id           key
     * @param name         name
     * @param style        style class
     * @param stereotype   stereotype
     * @param compartments compartments
     */
    public Box(final String id, final String name, final String style, final String stereotype,
            final List<List<String>> compartments) {
        this(id, name, style, stereotype, compartments, null, null);
    }

    /**
     * Returns the compartments that are written: without trailing empty compartments.
     *
     * @return the compartments; empty for a box with name only
     */
    public List<List<String>> writtenCompartments() {
        int last = compartments.size();
        while (last > 0 && compartments.get(last - 1).isEmpty()) {
            last--;
        }
        return compartments.subList(0, last);
    }

    /**
     * Returns this box with an abbreviation in front of its name.
     *
     * @param abbreviation the abbreviation; empty for none
     * @return the box
     */
    public Box withMark(final String abbreviation) {
        return new Box(id, name, style, stereotype, compartments, abbreviation, origin);
    }

    static void requireText(final String value, final String name) {
        Objects.requireNonNull(value, name);
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
    }
}
