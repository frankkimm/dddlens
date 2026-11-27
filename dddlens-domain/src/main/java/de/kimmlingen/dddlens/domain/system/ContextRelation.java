package de.kimmlingen.dddlens.domain.system;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Relationship of the context map between two bounded contexts or external systems: the downstream participant uses
 * the upstream one.
 *
 * @param downstream name of the using participant
 * @param upstream   name of the offering participant
 * @param kind       effective kind, or {@code null} if none is known
 * @param origin     where the kind comes from
 * @param evidence   signs of a suggested kind; empty otherwise
 * @param overridden suggestions the declared kind overrides
 */
public record ContextRelation(String downstream, String upstream, RelationKind kind, Origin origin,
        List<String> evidence, List<KindSuggestion> overridden) implements Comparable<ContextRelation> {

    private static final Comparator<ContextRelation> ORDER = Comparator.comparing(ContextRelation::downstream)
        .thenComparing(ContextRelation::upstream);

    /**
     * Validates the components and copies the lists.
     *
     * @param downstream downstream participant
     * @param upstream   upstream participant
     * @param kind       kind or {@code null}
     * @param origin     origin; {@link Origin#NONE} exactly without kind
     * @param evidence   evidence; {@code null} becomes empty
     * @param overridden overridden suggestions; {@code null} becomes empty
     */
    public ContextRelation {
        Objects.requireNonNull(downstream, "downstream");
        Objects.requireNonNull(upstream, "upstream");
        Objects.requireNonNull(origin, "origin");
        if ((kind == null) != (origin == Origin.NONE)) {
            throw new IllegalArgumentException("a relationship has a kind exactly if its origin is not NONE");
        }
        evidence = evidence == null ? List.of() : List.copyOf(evidence);
        overridden = overridden == null ? List.of() : List.copyOf(overridden);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public int compareTo(final ContextRelation other) {
        return ORDER.compare(this, other);
    }

    /**
     * Where the kind of a relationship comes from.
     */
    public enum Origin {

        /** Declared in the workspace file. */
        DECLARED,

        /** Suggested by a rule from signs in the code. */
        SUGGESTED,

        /** Neither declared nor suggested. */
        NONE
    }
}
