package de.kimmlingen.dddlens.domain.usecase;

/**
 * How a participant of a use case view is reached.
 */
public enum Reach {

    /** Called directly from another participant. */
    DIRECT,

    /** Reached through an interface with several implementations; every implementation in scope counts. */
    VIA_INTERFACE,

    /** Calls the use case: an inbound adapter in front of it. */
    CALLER
}
