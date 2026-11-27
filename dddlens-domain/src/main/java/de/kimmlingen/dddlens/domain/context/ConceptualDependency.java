package de.kimmlingen.dddlens.domain.context;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Collections;
import java.util.Comparator;
import java.util.Objects;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * An application, or one of its parts, uses concepts of another system without necessarily calling it.
 *
 * @param partition part of the application whose types use the concepts; {@code null} for the whole application
 * @param owner     name of the system the concepts belong to
 * @param concepts  the used declared types
 * @param usedBy    the types using them, not empty
 */
public record ConceptualDependency(String partition, String owner, SortedSet<TypeRef> concepts,
        SortedSet<TypeRef> usedBy) implements Comparable<ConceptualDependency> {

    private static final Comparator<ConceptualDependency> ORDER = Comparator
        .comparing(ConceptualDependency::owner).thenComparing(ConceptualDependency::partition,
            Comparator.nullsFirst(Comparator.naturalOrder()));

    /**
     * Validates the components.
     *
     * @param partition part or {@code null}
     * @param owner     not {@code null}
     * @param concepts  not empty
     * @param usedBy    not empty
     */
    public ConceptualDependency {
        Objects.requireNonNull(owner, "owner");
        if (concepts == null || concepts.isEmpty() || usedBy == null || usedBy.isEmpty()) {
            throw new IllegalArgumentException("a conceptual dependency needs concepts and users");
        }
        concepts = Collections.unmodifiableSortedSet(new TreeSet<>(concepts));
        usedBy = Collections.unmodifiableSortedSet(new TreeSet<>(usedBy));
    }

    /**
     * Orders by owner and part.
     *
     * @param other other dependency
     * @return the order
     */
    @Override
    public int compareTo(final ConceptualDependency other) {
        return ORDER.compare(this, other);
    }
}
