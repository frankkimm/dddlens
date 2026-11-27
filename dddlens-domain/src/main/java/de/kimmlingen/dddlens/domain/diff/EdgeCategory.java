package de.kimmlingen.dddlens.domain.diff;

/**
 * Kind of element at the edges of an application.
 */
public enum EdgeCategory {

    /** Type with the role {@code PRIMARY_PORT}. */
    INBOUND_PORT,

    /** Type with the role {@code SECONDARY_PORT}. */
    OUTBOUND_PORT,

    /** Inbound adapter. */
    INBOUND_ADAPTER,

    /** Outbound adapter. */
    OUTBOUND_ADAPTER,

    /** Interface an inbound adapter offers. */
    OFFERED_INTERFACE,

    /** Interface of a partner system an outbound adapter uses. */
    USED_INTERFACE,

    /** Operation of an offered or used interface, with HTTP method and path. */
    OPERATION,

    /** Persistence type. */
    PERSISTENCE_TYPE,

    /** Table of a persistence type. */
    TABLE,

    /** Foreign key of the schema. */
    FOREIGN_KEY;

    /**
     * Tells whether the category comes from the section of the edges of the export rather than from the roles.
     *
     * @return {@code false} for ports, {@code true} otherwise
     */
    public boolean fromEdgesSection() {
        return this != INBOUND_PORT && this != OUTBOUND_PORT;
    }
}
