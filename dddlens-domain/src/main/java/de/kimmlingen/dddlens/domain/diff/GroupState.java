package de.kimmlingen.dddlens.domain.diff;

import java.util.List;

/**
 * Whether a group of the comparison could be compared. A group is not comparable if one of the exports does not
 * record it, e.g. an export of an earlier dddlens version without the edges of the application.
 *
 * @param comparable {@code true} if the group was compared
 * @param missingIn  the states whose export lacks the group, {@code from} and/or {@code to}; empty if comparable
 */
public record GroupState(boolean comparable, List<String> missingIn) {

    /** State of a compared group. */
    public static final GroupState COMPARED = new GroupState(true, List.of());

    /** Name of the older state. */
    public static final String FROM = "from";

    /** Name of the newer state. */
    public static final String TO = "to";

    /**
     * Validates the components.
     *
     * @param comparable whether compared
     * @param missingIn  empty exactly if comparable
     */
    public GroupState {
        missingIn = missingIn == null ? List.of() : List.copyOf(missingIn);
        if (comparable != missingIn.isEmpty()) {
            throw new IllegalArgumentException("a group is not comparable exactly if a state lacks it");
        }
    }

    /**
     * Determines the state from what the two exports record.
     *
     * @param knownInFrom whether the older export records the group
     * @param knownInTo   whether the newer export records the group
     * @return compared if both record it, otherwise not comparable with the states that lack it
     */
    public static GroupState of(final boolean knownInFrom, final boolean knownInTo) {
        if (knownInFrom && knownInTo) {
            return COMPARED;
        }
        return new GroupState(false, knownInFrom ? List.of(TO) : knownInTo ? List.of(FROM) : List.of(FROM, TO));
    }
}
