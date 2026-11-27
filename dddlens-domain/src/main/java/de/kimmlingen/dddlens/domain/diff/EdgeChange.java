package de.kimmlingen.dddlens.domain.diff;

import java.util.Comparator;
import java.util.Objects;

/**
 * Element at the edges of the application that exists only in one of two states.
 *
 * @param category kind of element
 * @param added    {@code true} if it exists only in the newer state, {@code false} if only in the older one
 * @param subject  the element, e.g. the qualified name of a port or an operation with HTTP method and path
 * @param owner    the element it belongs to, e.g. the interface of an operation; {@code null} if none
 */
public record EdgeChange(EdgeCategory category, boolean added, String subject, String owner)
        implements Comparable<EdgeChange> {

    private static final Comparator<EdgeChange> ORDER = Comparator.comparing(EdgeChange::category)
        .thenComparing(EdgeChange::owner, Comparator.nullsFirst(Comparator.naturalOrder()))
        .thenComparing(EdgeChange::subject).thenComparing(EdgeChange::added);

    /**
     * Validates the components.
     *
     * @param category not {@code null}
     * @param added    direction of the change
     * @param subject  not {@code null}
     * @param owner    owner or {@code null}
     */
    public EdgeChange {
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(subject, "subject");
    }

    /**
     * Orders by category, owner, subject, removed before added.
     *
     * @param other other change
     * @return the order
     */
    @Override
    public int compareTo(final EdgeChange other) {
        return ORDER.compare(this, other);
    }
}
