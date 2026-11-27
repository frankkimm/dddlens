package de.kimmlingen.dddlens.domain.model;

import java.util.Comparator;
import java.util.Objects;

/**
 * Directed relation between two types.
 *
 * @param from        source type
 * @param to          target type
 * @param kind        kind of relation
 * @param label       optional label, e.g. a field name or a mapper name; empty if none
 * @param cardinality cardinality on the target side
 */
public record Relation(TypeRef from, TypeRef to, RelationKind kind, String label, Cardinality cardinality)
        implements Comparable<Relation> {

    private static final Comparator<Relation> ORDER = Comparator.comparing(Relation::from)
        .thenComparing(Relation::to)
        .thenComparing(Relation::kind)
        .thenComparing(Relation::label)
        .thenComparing(Relation::cardinality);

    /**
     * Validates the components.
     *
     * @param from        source type
     * @param to          target type
     * @param kind        kind of relation
     * @param label       label; {@code null} becomes empty
     * @param cardinality cardinality; {@code null} becomes {@link Cardinality#ONE}
     */
    public Relation {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(kind, "kind");
        label = label == null ? "" : label;
        cardinality = cardinality == null ? Cardinality.ONE : cardinality;
    }

    /**
     * Creates a relation without label and with cardinality one.
     *
     * @param from source type
     * @param to   target type
     * @param kind kind of relation
     * @return the relation
     */
    public static Relation of(final TypeRef from, final TypeRef to, final RelationKind kind) {
        return new Relation(from, to, kind, "", Cardinality.ONE);
    }

    @Override
    public int compareTo(final Relation other) {
        return ORDER.compare(this, other);
    }
}
