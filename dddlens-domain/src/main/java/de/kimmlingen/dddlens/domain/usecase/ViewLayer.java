package de.kimmlingen.dddlens.domain.usecase;

/**
 * Layers of a use case view in their fixed order from left to right, derived from the roles of the participants.
 */
public enum ViewLayer {

    /** Inbound adapters calling the use case or receiving messages. */
    INBOUND_ADAPTER,

    /** The use case interface (inbound port). */
    INBOUND_PORT,

    /** Implementations and services of the application. */
    APPLICATION,

    /** Aggregates, entities and services of the domain. */
    DOMAIN,

    /** Outbound ports and repositories as interfaces. */
    OUTBOUND_PORT,

    /** Implementations of outbound ports. */
    OUTBOUND_ADAPTER,

    /** Repositories of a persistence technology and persistence types. */
    PERSISTENCE
}
