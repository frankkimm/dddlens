package de.kimmlingen.dddlens.domain.model;

/**
 * Cardinality of a field: a single value, an optional value or a collection.
 */
public enum Cardinality {
    /** Exactly one value. */
    ONE,
    /** Zero or one value (e.g. {@code Optional}). */
    OPTIONAL,
    /** Zero or more values (collections, arrays, maps). */
    MANY
}
