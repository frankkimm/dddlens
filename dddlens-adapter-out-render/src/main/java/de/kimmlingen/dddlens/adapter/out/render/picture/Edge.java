package de.kimmlingen.dddlens.adapter.out.render.picture;

import de.kimmlingen.dddlens.domain.model.Cardinality;
import java.util.Objects;

/**
 * Edge of a class diagram between two boxes or frames.
 *
 * @param from        key of the box or frame the edge starts at
 * @param to          key of the box or frame the edge ends at
 * @param kind        kind of edge
 * @param label       label; empty for none
 * @param cardinality cardinality at the end of the edge, written after the label
 */
public record Edge(String from, String to, Kind kind, String label, Cardinality cardinality) implements Item {

    /**
     * Kind of an edge: how it is drawn.
     */
    public enum Kind {
        /** Part of a whole: solid line with filled diamond at the whole ({@code from}). */
        CONTAINS(End.DIAMOND, End.NONE, false, "+-"),
        /** Call or use: solid line with arrow. */
        CALLS(End.NONE, End.ARROW, false, "->"),
        /** Dependency such as a reference, mapping or data flow: dashed line with arrow. */
        DEPENDS(End.NONE, End.ARROW, true, "-->"),
        /** Inheritance from a supertype: dashed line with open triangle at the supertype ({@code to}). */
        INHERITS(End.NONE, End.TRIANGLE, true, "--:>"),
        /**
         * Implementation of an interface: like {@link #INHERITS}, but written from the interface, so that it stands
         * above its implementation.
         */
        IMPLEMENTS(End.NONE, End.TRIANGLE, true, "--:>");

        private final End tail;
        private final End head;
        private final boolean dashed;
        private final String symbol;

        Kind(final End tail, final End head, final boolean dashed, final String symbol) {
            this.tail = tail;
            this.head = head;
            this.dashed = dashed;
            this.symbol = symbol;
        }

        /**
         * Returns the decoration at the start of the edge.
         *
         * @return the decoration
         */
        public End tail() {
            return tail;
        }

        /**
         * Returns the decoration at the end of the edge.
         *
         * @return the decoration
         */
        public End head() {
            return head;
        }

        /**
         * Tells whether the line is dashed.
         *
         * @return {@code true} for a dashed line
         */
        public boolean dashed() {
            return dashed;
        }

        /**
         * Returns the nomnoml arrow of an edge without label from {@code from} to {@code to}.
         *
         * @return the arrow
         */
        String symbol() {
            return symbol;
        }
    }

    /**
     * Decoration at one end of an edge.
     */
    public enum End {
        /** Plain end. */
        NONE,
        /** Arrow. */
        ARROW,
        /** Open triangle. */
        TRIANGLE,
        /** Filled diamond. */
        DIAMOND
    }

    /**
     * Validates the components.
     *
     * @param from        start; must not be blank
     * @param to          end; must not be blank
     * @param kind        kind
     * @param label       label; {@code null} becomes empty
     * @param cardinality cardinality; {@code null} becomes {@link Cardinality#ONE}
     */
    public Edge {
        Box.requireText(from, "from");
        Box.requireText(to, "to");
        Objects.requireNonNull(kind, "kind");
        label = label == null ? "" : label;
        cardinality = cardinality == null ? Cardinality.ONE : cardinality;
    }

    /**
     * Creates an edge with cardinality one.
     *
     * @param from  start
     * @param to    end
     * @param kind  kind
     * @param label label; {@code null} for none
     */
    public Edge(final String from, final String to, final Kind kind, final String label) {
        this(from, to, kind, label, null);
    }

    /**
     * Returns the text written at the edge: the label followed by the multiplicity of a cardinality other than one.
     *
     * @return the text; empty without label and multiplicity
     */
    public String text() {
        return label + switch (cardinality) {
            case MANY -> " 0..*";
            case OPTIONAL -> " 0..1";
            default -> "";
        };
    }
}
