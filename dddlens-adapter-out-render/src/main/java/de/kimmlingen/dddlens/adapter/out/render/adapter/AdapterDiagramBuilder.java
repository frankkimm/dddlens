package de.kimmlingen.dddlens.adapter.out.render.adapter;

import de.kimmlingen.dddlens.adapter.out.render.picture.Box;
import de.kimmlingen.dddlens.adapter.out.render.picture.ClassDiagram;
import de.kimmlingen.dddlens.adapter.out.render.picture.Edge;
import de.kimmlingen.dddlens.adapter.out.render.picture.Item;
import de.kimmlingen.dddlens.adapter.out.render.picture.Layout;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds the class diagram of an adapter diagram from its boxes and edges.
 *
 * <p>If equal class names come from different packages (e.g. equally named adapters or API models of two APIs), they
 * get the last package segment as prefix. Characters nomnoml reads as syntax are replaced in the members.
 */
final class AdapterDiagramBuilder {

    /**
     * Builds the diagram.
     *
     * @param graph   boxes and edges
     * @param fields  {@code true} to show the fields (first compartment)
     * @param methods {@code true} to show the methods (second compartment)
     * @return the class diagram
     */
    ClassDiagram build(final AdapterGraph graph, final boolean fields, final boolean methods) {
        final Map<String, String> names = displayNames(graph);
        final List<Item> items = new ArrayList<>();
        for (final AdapterGraph.Node node : graph.nodes()) {
            items.add(new Box(node.id(), names.get(node.id()), node.classifier(), node.stereotype(), List.of(
                fields ? node.members().stream().map(AdapterDiagramBuilder::escape).toList() : List.of(),
                methods ? node.methods().stream().map(AdapterDiagramBuilder::escape).toList() : List.of())));
        }
        for (final AdapterGraph.Edge edge : graph.edges()) {
            items.add(new Edge(edge.from(), edge.to(), kind(edge.kind()),
                edge.label() == null || edge.kind() == AdapterGraph.EdgeKind.IMPLEMENTS ? null
                    : escape(edge.label())));
        }
        return new ClassDiagram(ClassDiagram.Family.ADAPTER, Layout.DOWN, items);
    }

    private static Edge.Kind kind(final AdapterGraph.EdgeKind kind) {
        return switch (kind) {
            case ASSOCIATION -> Edge.Kind.CALLS;
            case DEPENDENCY -> Edge.Kind.DEPENDS;
            case IMPLEMENTS -> Edge.Kind.IMPLEMENTS;
            case COMPOSITION -> Edge.Kind.CONTAINS;
        };
    }

    private static Map<String, String> displayNames(final AdapterGraph graph) {
        final Map<String, Integer> counts = new HashMap<>();
        graph.nodes().forEach(node -> counts.merge(node.name(), 1, Integer::sum));
        final Map<String, String> names = new HashMap<>();
        for (final AdapterGraph.Node node : graph.nodes()) {
            String name = node.name();
            if (counts.get(name) > 1 && node.id().contains(".")) {
                final String packageName = node.id().substring(0, node.id().lastIndexOf('.'));
                name = packageName.substring(packageName.lastIndexOf('.') + 1) + "." + name;
            }
            names.put(node.id(), name);
        }
        return names;
    }

    private static String escape(final String text) {
        return text.replace("[", "(").replace("]", ")").replace("|", "/").replace(";", ",").replace("#", "");
    }
}
