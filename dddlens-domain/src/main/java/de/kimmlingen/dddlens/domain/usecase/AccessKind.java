package de.kimmlingen.dddlens.domain.usecase;

/**
 * How a use case uses an aggregate, a table or the whole use case: reading only, also writing, or not derivable.
 */
public enum AccessKind {

    /** Reads only. */
    READ,

    /** Writes, and may read as well. */
    WRITE,

    /** Not derivable from the code. */
    UNKNOWN
}
