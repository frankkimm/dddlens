package de.kimmlingen.dddlens.domain.diff;

import de.kimmlingen.dddlens.domain.export.ExportedRelation;
import java.util.Objects;

/**
 * Relation between types that exists only in one of two states.
 *
 * @param added    {@code true} if it exists only in the newer state, {@code false} if only in the older one
 * @param relation the relation
 */
public record RelationChange(boolean added, ExportedRelation relation) implements Comparable<RelationChange> {

    /**
     * Validates the components.
     *
     * @param added    direction of the change
     * @param relation not {@code null}
     */
    public RelationChange {
        Objects.requireNonNull(relation, "relation");
    }

    /**
     * Orders by the relation, removed before added.
     *
     * @param other other change
     * @return the order
     */
    @Override
    public int compareTo(final RelationChange other) {
        final int byRelation = relation.compareTo(other.relation);
        return byRelation != 0 ? byRelation : Boolean.compare(added, other.added);
    }
}
