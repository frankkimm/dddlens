package de.kimmlingen.dddlens.domain.usecase;

/**
 * Which use cases get a view.
 */
public enum UseCaseSelection {

    /** Every entry, reading and writing. */
    ALL,

    /** Writing use cases only. */
    WRITING
}
