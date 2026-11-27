package de.kimmlingen.dddlens.domain.analysis;

import java.util.Objects;

/**
 * Proposed entry of {@code scope.ignorePackages}. Such proposals rest on the absence of roles only, so their
 * confidence is always low.
 *
 * @param pattern package pattern relative to the base package, e.g. {@code ..mapper..}
 * @param types   number of types in the package
 * @param reason  why the package is to be ignored
 */
public record IgnoreProposal(String pattern, int types, String reason) {

    /**
     * Validates the proposal.
     *
     * @param pattern not blank
     * @param types   positive
     * @param reason  {@code null} becomes empty
     */
    public IgnoreProposal {
        Objects.requireNonNull(pattern, "pattern");
        if (pattern.isBlank() || types <= 0) {
            throw new IllegalArgumentException("an ignored package needs a pattern and types: " + pattern);
        }
        reason = reason == null ? "" : reason;
    }

    /**
     * Confidence of the proposal.
     *
     * @return always {@link Confidence#LOW}
     */
    public Confidence confidence() {
        return Confidence.LOW;
    }
}
