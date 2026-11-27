package de.kimmlingen.dddlens.domain.usecase;

/**
 * Kind of an endpoint where the chain of a use case ends.
 */
public enum EndpointKind {

    /** A database table. */
    TABLE,

    /** A database whose tables are not known. */
    DATABASE,

    /** A system outside the application, reached through a client. */
    EXTERNAL_SYSTEM,

    /** A message channel the use case sends to. */
    CHANNEL,

    /** An application of the workspace that is not analysed. */
    UNANALYSED_APPLICATION
}
