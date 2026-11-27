package de.kimmlingen.dddlens.domain.diff;

import java.util.Collections;
import java.util.Objects;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * Change of one type between two states.
 *
 * @param type         qualified name in the newer state; for a removed type in the older one
 * @param previousName qualified name in the older state; only for a moved type, otherwise {@code null}
 * @param kinds        kinds of change, not empty
 * @param before       the type in the older state; {@code null} for an added type
 * @param after        the type in the newer state; {@code null} for a removed type
 */
public record TypeChange(String type, String previousName, SortedSet<ChangeKind> kinds, TypeSnapshot before,
        TypeSnapshot after) {

    /**
     * Validates the components.
     *
     * @param type         not {@code null}
     * @param previousName name or {@code null}; required with {@link ChangeKind#MOVED}
     * @param kinds        not empty
     * @param before       snapshot or {@code null}; required unless the type was added
     * @param after        snapshot or {@code null}; required unless the type was removed
     */
    public TypeChange {
        Objects.requireNonNull(type, "type");
        if (kinds == null || kinds.isEmpty()) {
            throw new IllegalArgumentException("a type change needs at least one kind: " + type);
        }
        kinds = Collections.unmodifiableSortedSet(new TreeSet<>(kinds));
        if (kinds.contains(ChangeKind.MOVED) != (previousName != null)) {
            throw new IllegalArgumentException("a previous name belongs to a moved type only: " + type);
        }
        if (before == null && !kinds.contains(ChangeKind.ADDED)
            || after == null && !kinds.contains(ChangeKind.REMOVED)) {
            throw new IllegalArgumentException("snapshot missing for " + type);
        }
    }

    /**
     * Tells whether the change has a kind.
     *
     * @param kind the kind
     * @return {@code true} if the change has it
     */
    public boolean is(final ChangeKind kind) {
        return kinds.contains(kind);
    }
}
