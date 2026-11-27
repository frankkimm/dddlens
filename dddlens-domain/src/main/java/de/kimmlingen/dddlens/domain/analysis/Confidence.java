package de.kimmlingen.dddlens.domain.analysis;

import java.util.Locale;

/**
 * How sure the analysis is about a proposed role. The order is {@code LOW < MEDIUM < HIGH}.
 */
public enum Confidence {

    /** One sign only; the user should check the proposal first. */
    LOW,

    /** Package together with name ending or kind of the type. */
    MEDIUM,

    /** At least one structural sign and a further one. */
    HIGH;

    /**
     * Name in the outputs.
     *
     * @return the lower-case name, e.g. {@code high}
     */
    public String label() {
        return name().toLowerCase(Locale.ROOT);
    }

    /**
     * The lower of two confidences.
     *
     * @param other the other confidence
     * @return the lower one
     */
    public Confidence min(final Confidence other) {
        return compareTo(other) <= 0 ? this : other;
    }
}
