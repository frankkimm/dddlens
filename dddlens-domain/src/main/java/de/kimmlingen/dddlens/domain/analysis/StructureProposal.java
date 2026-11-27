package de.kimmlingen.dddlens.domain.analysis;

import java.util.Comparator;
import java.util.List;

/**
 * Proposed scope, heuristics and adapter section of the configuration.
 *
 * @param scopePackages         {@code scope.packages}, relative to the base package
 * @param ignorePackages        proposed {@code scope.ignorePackages}, sorted by pattern
 * @param inheritRoleToSubtypes value of {@code heuristics.inheritRoleToSubtypes}
 * @param adapters              adapter section, {@code null} without adapters
 */
public record StructureProposal(List<String> scopePackages, List<IgnoreProposal> ignorePackages,
        boolean inheritRoleToSubtypes, AdapterStructure adapters) {

    /**
     * Copies the lists and sorts the ignored packages; an empty adapter section becomes {@code null}.
     *
     * @param scopePackages         {@code null} becomes empty
     * @param ignorePackages        {@code null} becomes empty
     * @param inheritRoleToSubtypes any
     * @param adapters              any
     */
    public StructureProposal {
        scopePackages = scopePackages == null ? List.of() : List.copyOf(scopePackages);
        ignorePackages = ignorePackages == null ? List.of() : ignorePackages.stream()
            .sorted(Comparator.comparing(IgnoreProposal::pattern)).toList();
        adapters = adapters == null || adapters.isEmpty() ? null : adapters;
    }

    /**
     * Copies the proposal with another adapter section.
     *
     * @param newAdapters the adapter section
     * @return the copy
     */
    public StructureProposal withAdapters(final AdapterStructure newAdapters) {
        return new StructureProposal(scopePackages, ignorePackages, inheritRoleToSubtypes, newAdapters);
    }

    /**
     * Copies the proposal with other ignored packages.
     *
     * @param newIgnorePackages the ignored packages
     * @return the copy
     */
    public StructureProposal withIgnorePackages(final List<IgnoreProposal> newIgnorePackages) {
        return new StructureProposal(scopePackages, newIgnorePackages, inheritRoleToSubtypes, adapters);
    }
}
