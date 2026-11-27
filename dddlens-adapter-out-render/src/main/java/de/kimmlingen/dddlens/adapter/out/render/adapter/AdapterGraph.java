package de.kimmlingen.dddlens.adapter.out.render.adapter;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Boxes and edges of an adapter diagram in the order they were added.
 */
final class AdapterGraph {

    private final Map<String, Node> nodes = new LinkedHashMap<>();

    private final Set<Edge> edges = new LinkedHashSet<>();

    /**
     * Kind of an edge and its nomnoml arrow.
     */
    enum EdgeKind {

        /** Use, solid with arrow. */
        ASSOCIATION("->"),

        /** Dependency or mapping, dashed with arrow. */
        DEPENDENCY("-->"),

        /** Implementation of an interface, dashed with open triangle. */
        IMPLEMENTS("--:>"),

        /** Part, solid with filled diamond at the whole. */
        COMPOSITION("+-");

        private final String symbol;

        EdgeKind(final String symbol) {
            this.symbol = symbol;
        }

        /**
         * Returns the nomnoml arrow.
         *
         * @return the arrow
         */
        String symbol() {
            return symbol;
        }
    }

    /**
     * Box in the diagram.
     *
     * @param id         unique key, usually the binary class name
     * @param name       displayed name
     * @param classifier nomnoml style class, e.g. {@code CT}
     * @param stereotype stereotype without angle brackets, e.g. {@code Controller}
     * @param members    lines of the first compartment (fields, columns, enum values)
     * @param methods    lines of the second compartment (method signatures)
     */
    record Node(String id, String name, String classifier, String stereotype, List<String> members,
            List<String> methods) {

        /**
         * Copies the lines.
         *
         * @param id         key
         * @param name       name
         * @param classifier style class
         * @param stereotype stereotype
         * @param members    fields; {@code null} becomes empty
         * @param methods    method signatures; {@code null} becomes empty
         */
        Node {
            members = members == null ? List.of() : List.copyOf(members);
            methods = methods == null ? List.of() : List.copyOf(methods);
        }

        /**
         * Creates a box without methods.
         *
         * @param id         key
         * @param name       name
         * @param classifier style class
         * @param stereotype stereotype
         * @param members    fields
         */
        Node(final String id, final String name, final String classifier, final String stereotype,
                final List<String> members) {
            this(id, name, classifier, stereotype, members, List.of());
        }
    }

    /**
     * Edge between two boxes.
     *
     * @param from  key of the source box
     * @param to    key of the target box
     * @param kind  kind of edge
     * @param label label or {@code null}
     */
    record Edge(String from, String to, EdgeKind kind, String label) {
    }

    /**
     * Adds a box unless its key exists.
     *
     * @param node the box
     * @return {@code true} if it is new
     */
    boolean add(final Node node) {
        return nodes.putIfAbsent(node.id(), node) == null;
    }

    /**
     * Checks whether a box exists.
     *
     * @param id key
     * @return {@code true} if it exists
     */
    boolean has(final String id) {
        return nodes.containsKey(id);
    }

    /**
     * Adds an edge; duplicates are ignored.
     *
     * @param from  source box
     * @param to    target box
     * @param kind  kind
     * @param label label or {@code null}
     */
    void connect(final String from, final String to, final EdgeKind kind, final String label) {
        edges.add(new Edge(from, to, kind, label));
    }

    /**
     * Checks whether two boxes are connected by an edge of a kind, in either direction.
     *
     * @param first  one box
     * @param second the other box
     * @param kind   kind of edge
     * @return {@code true} if such an edge exists
     */
    boolean connected(final String first, final String second, final EdgeKind kind) {
        return edges.stream().anyMatch(edge -> edge.kind() == kind
            && (edge.from().equals(first) && edge.to().equals(second)
                || edge.from().equals(second) && edge.to().equals(first)));
    }

    /**
     * Returns the boxes.
     *
     * @return boxes in order of addition
     */
    Collection<Node> nodes() {
        return List.copyOf(nodes.values());
    }

    /**
     * Returns the edges.
     *
     * @return edges in order of addition
     */
    List<Edge> edges() {
        return new ArrayList<>(edges);
    }
}
