package de.kimmlingen.dddlens.domain.usecase;

/**
 * Why the chain of a use case cannot be followed further at a point.
 */
public enum OpenEndReason {

    /** An outbound port without an adapter implementing it. */
    PORT_WITHOUT_ADAPTER,

    /** A use case or service interface without an implementation in scope. */
    NO_IMPLEMENTATION,

    /** A type in scope without a role is called. */
    UNASSIGNED_TYPE,

    /** No inbound adapter calls the use case. */
    NO_INBOUND_ADAPTER
}
