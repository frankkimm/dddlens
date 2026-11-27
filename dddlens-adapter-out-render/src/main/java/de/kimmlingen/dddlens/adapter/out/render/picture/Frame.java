package de.kimmlingen.dddlens.adapter.out.render.picture;

import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Frame of a class diagram around boxes, edges and further frames, e.g. an aggregate or the model of a root.
 *
 * @param id         unique key in the diagram
 * @param title      title of the frame
 * @param style      style class of the frame, e.g. {@code AF}
 * @param stereotype stereotype of the frame, e.g. {@code Model}
 * @param items      boxes, edges and frames inside, in writing order
 */
public record Frame(String id, String title, String style, String stereotype, List<Item> items) implements Item {

    /**
     * Validates the components and copies the items.
     *
     * @param id         key; must not be blank
     * @param title      title; must not be blank
     * @param style      style class; must not be blank
     * @param stereotype stereotype; must not be blank
     * @param items      items; {@code null} becomes empty
     */
    public Frame {
        Box.requireText(id, "id");
        Box.requireText(title, "title");
        Box.requireText(style, "style");
        Box.requireText(stereotype, "stereotype");
        items = items == null ? List.of() : List.copyOf(items);
    }

    /**
     * Returns this frame with its items changed.
     *
     * @param change change of every item
     * @return the frame
     */
    Frame map(final UnaryOperator<Item> change) {
        return new Frame(id, title, style, stereotype, items.stream().map(change).toList());
    }
}
