package de.kimmlingen.dddlens.domain.analysis;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * What an architecture profile proposes for an application: one candidate per type and the structure.
 *
 * @param candidates the candidates, at most one per type, sorted by type
 * @param structure  scope, heuristics and adapter section
 */
public record ProfileProposal(List<RoleCandidate> candidates, StructureProposal structure) {

    /**
     * Sorts the candidates and checks that each type has at most one.
     *
     * @param candidates {@code null} becomes empty
     * @param structure  not {@code null}
     */
    public ProfileProposal {
        Objects.requireNonNull(structure, "structure");
        candidates = candidates == null ? List.of()
            : candidates.stream().sorted(Comparator.comparing(RoleCandidate::type)).toList();
        if (candidates.stream().map(RoleCandidate::type).distinct().count() != candidates.size()) {
            throw new IllegalArgumentException("at most one candidate per type");
        }
    }
}
