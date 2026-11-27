package de.kimmlingen.dddlens.domain.analysis;

import java.util.Collection;
import java.util.List;

/**
 * Derives the confidence of a proposed role from its signs: high with at least one structural sign and a further one,
 * medium with two or more signs without a structural one, low with a single sign. Equal signs count once.
 */
public final class ConfidenceRule {

    /**
     * Rates the signs of a proposed role.
     *
     * @param evidence the signs, not empty
     * @return the confidence
     * @throws IllegalArgumentException if there is no sign
     */
    public Confidence rate(final Collection<Evidence> evidence) {
        if (evidence == null || evidence.isEmpty()) {
            throw new IllegalArgumentException("a proposed role needs at least one sign");
        }
        final List<Evidence> distinct = evidence.stream().distinct().toList();
        if (distinct.size() == 1) {
            return Confidence.LOW;
        }
        return distinct.stream().anyMatch(sign -> sign.kind().strong()) ? Confidence.HIGH : Confidence.MEDIUM;
    }
}
