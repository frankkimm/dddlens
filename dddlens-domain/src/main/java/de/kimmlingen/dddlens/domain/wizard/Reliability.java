package de.kimmlingen.dddlens.domain.wizard;

/**
 * How reliable the model of a project is, by where its types come from.
 */
public enum Reliability {

    /** From compiled classes: types, members and calls as the compiler sees them. */
    HIGH,

    /** From source text without build: types and members, calls as far as the sources resolve. */
    MEDIUM
}
