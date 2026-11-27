package de.kimmlingen.dddlens.domain.adapter;

/**
 * Direction of a type at an operation, or of a model at a client.
 */
public enum Direction {
    /** Passed in: parameter of an operation, request of a client. */
    INPUT,
    /** Returned: result of an operation, response of a client. */
    OUTPUT
}
