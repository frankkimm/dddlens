package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Collections;
import java.util.Comparator;
import java.util.Objects;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * Conceptual dependency between systems: an application uses concepts of another system, e.g. its identifiers,
 * without necessarily calling it.
 *
 * @param from          the using application
 * @param fromPartition the using bounded context of the application; {@code null} for the application as a whole
 * @param to            the system the concepts belong to
 * @param concepts      the used concepts
 * @param usedBy        the using types
 */
public record ConceptualRelation(String from, String fromPartition, String to, SortedSet<TypeRef> concepts,
        SortedSet<TypeRef> usedBy) implements Comparable<ConceptualRelation> {

    private static final Comparator<ConceptualRelation> ORDER = Comparator.comparing(ConceptualRelation::from)
        .thenComparing(ConceptualRelation::fromPartition, Comparator.nullsFirst(Comparator.naturalOrder()))
        .thenComparing(ConceptualRelation::to);

    /**
     * Validates the components.
     *
     * @param from          not {@code null}
     * @param fromPartition part or {@code null}
     * @param to            not {@code null}
     * @param concepts      concepts; {@code null} becomes empty
     * @param usedBy        users; {@code null} becomes empty
     */
    public ConceptualRelation {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        concepts = Collections.unmodifiableSortedSet(concepts == null ? new TreeSet<>() : new TreeSet<>(concepts));
        usedBy = Collections.unmodifiableSortedSet(usedBy == null ? new TreeSet<>() : new TreeSet<>(usedBy));
    }

    /**
     * Orders by the using application and bounded context and the owner.
     *
     * @param other other relation
     * @return the order
     */
    @Override
    public int compareTo(final ConceptualRelation other) {
        return ORDER.compare(this, other);
    }
}
