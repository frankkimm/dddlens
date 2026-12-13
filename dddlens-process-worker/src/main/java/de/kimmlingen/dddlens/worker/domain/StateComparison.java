package de.kimmlingen.dddlens.worker.domain;

import java.util.Objects;

/**
 * How the analysed state differs from the last recorded one.
 *
 * @param from        the last recorded state, a commit
 * @param to          the analysed state
 * @param differences number of elements that were added, removed or changed
 */
public record StateComparison(String from, String to, int differences) {

    /**
     * Requires both states and a number that is not negative.
     *
     * @param from        the last recorded state
     * @param to          the analysed state
     * @param differences number of differences
     */
    public StateComparison {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        if (differences < 0) {
            throw new IllegalArgumentException("differences must not be negative: " + differences);
        }
    }

    /**
     * Whether the analysis found something a person has to look at before the pages change.
     *
     * @return {@code true} if anything differs
     */
    public boolean newFindings() {
        return differences > 0;
    }
}
