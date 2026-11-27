package de.kimmlingen.dddlens.domain.export;

import java.util.Comparator;
import java.util.Objects;

/**
 * Relation between two types of a model export.
 *
 * @param from        qualified name of the source type
 * @param to          qualified name of the target type
 * @param kind        kind of relation, e.g. {@code CONTAINS}
 * @param label       label, e.g. a field name; {@code null} without label
 * @param cardinality cardinality; {@code null} becomes empty
 */
public record ExportedRelation(String from, String to, String kind, String label, String cardinality)
        implements Comparable<ExportedRelation> {

    private static final Comparator<String> TEXT = Comparator.nullsFirst(Comparator.naturalOrder());

    private static final Comparator<ExportedRelation> ORDER = Comparator.comparing(ExportedRelation::from)
        .thenComparing(ExportedRelation::to).thenComparing(ExportedRelation::kind)
        .thenComparing(ExportedRelation::label, TEXT).thenComparing(ExportedRelation::cardinality);

    /**
     * Validates and normalises the components.
     *
     * @param from        not {@code null}
     * @param to          not {@code null}
     * @param kind        kind; {@code null} becomes empty
     * @param label       label; blank becomes {@code null}
     * @param cardinality cardinality; {@code null} becomes empty
     */
    public ExportedRelation {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        kind = kind == null ? "" : kind;
        label = label == null || label.isBlank() ? null : label;
        cardinality = cardinality == null ? "" : cardinality;
    }

    /**
     * Returns the relation with other names of its ends, e.g. after a type moved to another package.
     *
     * @param newFrom name of the source type
     * @param newTo   name of the target type
     * @return the renamed relation
     */
    public ExportedRelation withEnds(final String newFrom, final String newTo) {
        return new ExportedRelation(newFrom, newTo, kind, label, cardinality);
    }

    /**
     * Orders by source, target, kind, label and cardinality.
     *
     * @param other other relation
     * @return the order
     */
    @Override
    public int compareTo(final ExportedRelation other) {
        return ORDER.compare(this, other);
    }
}
