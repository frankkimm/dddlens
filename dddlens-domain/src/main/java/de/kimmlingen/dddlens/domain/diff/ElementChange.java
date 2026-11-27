package de.kimmlingen.dddlens.domain.diff;

import java.util.List;
import java.util.Objects;

/**
 * A part, use case or interface that differs between two states, with what it gained and lost.
 *
 * <p>The members are keys {@code <kind>:<name>}: {@code type:} for types of a part or participants of a use case,
 * {@code part:} for parts a part uses, {@code operation:} for operations, and the kind of an endpoint, e.g.
 * {@code TABLE:}, for what a use case reaches.</p>
 *
 * @param name    name of the element in the newer state, or in the older one if it was removed
 * @param kind    added, removed or changed
 * @param added   members only in the newer state; all of them if the element was added
 * @param removed members only in the older state; all of them if the element was removed
 */
public record ElementChange(String name, Kind kind, List<String> added, List<String> removed) {

    /**
     * Validates and copies the components.
     *
     * @param name    not {@code null}
     * @param kind    not {@code null}
     * @param added   {@code null} becomes empty
     * @param removed {@code null} becomes empty
     */
    public ElementChange {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(kind, "kind");
        added = added == null ? List.of() : List.copyOf(added);
        removed = removed == null ? List.of() : List.copyOf(removed);
    }

    /**
     * How an element differs.
     */
    public enum Kind {

        /** Only in the newer state. */
        ADDED,

        /** Only in the older state. */
        REMOVED,

        /** In both states with other members. */
        CHANGED
    }
}
