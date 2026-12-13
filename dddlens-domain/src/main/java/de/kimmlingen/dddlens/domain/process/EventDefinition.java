package de.kimmlingen.dddlens.domain.process;

import java.util.Locale;

/**
 * What an event waits for or throws.
 */
public enum EventDefinition {

    /** Plain event. */
    NONE,

    /** A message. */
    MESSAGE,

    /** A point in time, a duration or a cycle. */
    TIMER,

    /** An error. */
    ERROR,

    /** A signal. */
    SIGNAL,

    /** An escalation. */
    ESCALATION,

    /** A condition. */
    CONDITIONAL,

    /** A link inside the process. */
    LINK,

    /** A compensation. */
    COMPENSATION,

    /** Cancellation of a transaction. */
    CANCEL,

    /** End of all paths. */
    TERMINATE;

    /**
     * Name for exports, e.g. {@code message}.
     *
     * @return the name in lower case
     */
    public String label() {
        return name().toLowerCase(Locale.ROOT);
    }
}
