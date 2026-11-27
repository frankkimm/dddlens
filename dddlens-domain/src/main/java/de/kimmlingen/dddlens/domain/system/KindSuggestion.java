package de.kimmlingen.dddlens.domain.system;

import java.util.List;
import java.util.Objects;

/**
 * Kind of a relationship proposed by a rule from signs in the code.
 *
 * @param kind     proposed kind
 * @param rule     name of the rule
 * @param evidence signs the proposal rests on, as short texts
 */
public record KindSuggestion(RelationKind kind, String rule, List<String> evidence) {

    /**
     * Validates the components and copies the list.
     *
     * @param kind     kind
     * @param rule     rule
     * @param evidence evidence; {@code null} becomes empty
     */
    public KindSuggestion {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(rule, "rule");
        evidence = evidence == null ? List.of() : List.copyOf(evidence);
    }
}
