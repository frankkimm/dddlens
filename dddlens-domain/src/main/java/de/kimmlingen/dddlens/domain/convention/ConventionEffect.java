package de.kimmlingen.dddlens.domain.convention;

import java.util.List;
import java.util.Objects;

/**
 * What a convention did in a run: how many types or entries it decided, with a few examples.
 *
 * @param convention the convention
 * @param count      number of types or entries it decided
 * @param examples   up to five of them
 */
public record ConventionEffect(Convention convention, int count, List<String> examples) {

    /** Number of examples kept. */
    public static final int EXAMPLES = 5;

    /**
     * Checks the values and keeps at most {@link #EXAMPLES} examples.
     *
     * @param convention the convention; not {@code null}
     * @param count      number; not negative
     * @param examples   examples; {@code null} becomes empty
     */
    public ConventionEffect {
        Objects.requireNonNull(convention, "convention");
        if (count < 0) {
            throw new IllegalArgumentException("a count cannot be negative: " + count);
        }
        examples = examples == null ? List.of() : List.copyOf(examples.subList(0, Math.min(EXAMPLES,
            examples.size())));
    }
}
