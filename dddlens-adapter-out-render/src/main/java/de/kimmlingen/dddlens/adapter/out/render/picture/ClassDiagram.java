package de.kimmlingen.dddlens.adapter.out.render.picture;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * Format-neutral class diagram: boxes, frames and edges in writing order, a legend, title, footer and layout. The
 * writers for nomnoml and PlantUML write it without reading any diagram text.
 *
 * @param family family of the diagram; decides the palette and the header of the texts
 * @param title  title of the diagram; empty for none
 * @param footer footer with the versions; empty for none
 * @param layout arrangement
 * @param items  top-level boxes, frames and edges in writing order
 * @param legend legend; {@link Legend#NONE} for none
 */
public record ClassDiagram(Family family, String title, String footer, Layout layout, List<Item> items,
        Legend legend) {

    /**
     * Family of a class diagram.
     */
    public enum Family {
        /** Domain diagrams and the domain picture. */
        DOMAIN,
        /** Adapter diagrams. */
        ADAPTER,
        /** Views of the use cases: frames per layer from left to right, inside them frames per part. */
        USE_CASE,
        /** The Maven modules: frames per layer from left to right, one box per module. */
        MODULES,
        /** The diagrams of a frontend: the frontend on top, the backends it calls below. */
        FRONTEND,
        /** The process map of a system: a column per application with its processes. */
        PROCESS_MAP
    }

    /**
     * Validates the invariants: keys are unique and every edge connects existing boxes or frames.
     *
     * @param family family
     * @param title  title; {@code null} becomes empty
     * @param footer footer; {@code null} becomes empty
     * @param layout layout; {@code null} becomes {@link Layout#DOWN}
     * @param items  items; {@code null} becomes empty
     * @param legend legend; {@code null} becomes {@link Legend#NONE}
     */
    public ClassDiagram {
        Objects.requireNonNull(family, "family");
        title = title == null ? "" : title;
        footer = footer == null ? "" : footer;
        layout = layout == null ? Layout.DOWN : layout;
        items = items == null ? List.of() : List.copyOf(items);
        legend = legend == null ? Legend.NONE : legend;
        final Set<String> ids = new HashSet<>();
        final List<Edge> edges = new ArrayList<>();
        collect(items, ids, edges);
        for (final Edge edge : edges) {
            if (!ids.contains(edge.from()) || !ids.contains(edge.to())) {
                throw new IllegalArgumentException("edge to an unknown box or frame: " + edge);
            }
        }
    }

    /**
     * Creates a diagram without title, footer and legend.
     *
     * @param family family
     * @param layout layout
     * @param items  items
     */
    public ClassDiagram(final Family family, final Layout layout, final List<Item> items) {
        this(family, null, null, layout, items, null);
    }

    private static void collect(final List<Item> items, final Set<String> ids, final List<Edge> edges) {
        for (final Item item : items) {
            switch (item) {
                case Box box -> unique(ids, box.id());
                case Frame frame -> {
                    unique(ids, frame.id());
                    collect(frame.items(), ids, edges);
                }
                case Edge edge -> edges.add(edge);
            }
        }
    }

    private static void unique(final Set<String> ids, final String id) {
        if (!ids.add(id)) {
            throw new IllegalArgumentException("key used twice: " + id);
        }
    }

    /**
     * Returns all boxes, also those in frames, in writing order.
     *
     * @return the boxes
     */
    public List<Box> boxes() {
        final List<Box> boxes = new ArrayList<>();
        boxes(items, boxes);
        return boxes;
    }

    private static void boxes(final List<Item> items, final List<Box> boxes) {
        for (final Item item : items) {
            if (item instanceof Box box) {
                boxes.add(box);
            } else if (item instanceof Frame frame) {
                boxes(frame.items(), boxes);
            }
        }
    }

    /**
     * Returns the boxes and frames by key.
     *
     * @return boxes and frames
     */
    public Map<String, Item> elements() {
        final Map<String, Item> elements = new HashMap<>();
        elements(items, elements);
        return elements;
    }

    private static void elements(final List<Item> items, final Map<String, Item> elements) {
        for (final Item item : items) {
            if (item instanceof Box box) {
                elements.put(box.id(), box);
            } else if (item instanceof Frame frame) {
                elements.put(frame.id(), frame);
                elements(frame.items(), elements);
            }
        }
    }

    /**
     * Returns this diagram with every box changed, also those in frames.
     *
     * @param change change of a box
     * @return the diagram
     */
    public ClassDiagram mapBoxes(final UnaryOperator<Box> change) {
        return new ClassDiagram(family, title, footer, layout, mapBoxes(items, change), legend);
    }

    private static List<Item> mapBoxes(final List<Item> items, final UnaryOperator<Box> change) {
        return items.stream().map(item -> switch (item) {
            case Box box -> (Item) change.apply(box);
            case Frame frame -> new Frame(frame.id(), frame.title(), frame.style(), frame.stereotype(),
                mapBoxes(frame.items(), change));
            case Edge edge -> edge;
        }).toList();
    }

    /**
     * Returns this diagram with title, footer and legend.
     *
     * @param newTitle  title
     * @param newFooter footer
     * @param newLegend legend
     * @return the diagram
     */
    public ClassDiagram completed(final String newTitle, final String newFooter, final Legend newLegend) {
        return new ClassDiagram(family, newTitle, newFooter, layout, items, newLegend);
    }
}
