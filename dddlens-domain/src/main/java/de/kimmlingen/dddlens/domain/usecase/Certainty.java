package de.kimmlingen.dddlens.domain.usecase;

/**
 * How certain a continuation of a use case view in another application is.
 */
public enum Certainty {

    /** The called operations lead to exactly these use cases. */
    CERTAIN,

    /** The operations could not be assigned; the use cases of the inbound adapter are possible. */
    POSSIBLE,

    /** Continued through a named message channel, asynchronously. */
    ASYNC
}
