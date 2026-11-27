package de.kimmlingen.dddlens.domain.diff;

/**
 * Kind of change of a type between two states. One type may carry several kinds, e.g. a changed role and a changed
 * layer; {@link #MOVED} and {@link #ROLE_CHANGED} exclude each other, because a moved type keeps its role.
 */
public enum ChangeKind {

    /** The type exists only in the newer state. */
    ADDED,

    /** The type exists only in the older state. */
    REMOVED,

    /** The type changed its package and kept simple name, kind and roles. */
    MOVED,

    /** The DDD or the hexagonal role changed. */
    ROLE_CHANGED,

    /** The roles stayed, but their details changed, e.g. the identity field. */
    DETAILS_CHANGED,

    /** The roles stayed, but they come from another source, e.g. a single assignment instead of a rule. */
    ASSIGNMENT_CHANGED,

    /** Layer or module changed. */
    PLACEMENT_CHANGED
}
