package de.kimmlingen.dddlens.application.exploration.model.view;

import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.system.ApiContract;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The keys of the specifications of HTTP operations in the views: the title of a specification, and the title with the
 * version where several contracts carry one title. The contracts of a system are merged by source or by title and
 * version, so two contracts of one title differ in their version and their keys stay apart; a specification a frontend
 * reads gets the key of the contract it was merged into.
 */
public final class SpecificationKeys {

    private final Set<String> shared;

    private SpecificationKeys(final Set<String> shared) {
        this.shared = Set.copyOf(shared);
    }

    /**
     * The keys of the contracts of a system.
     *
     * @param contracts the contracts; may be empty
     * @return the keys
     */
    public static SpecificationKeys of(final List<ApiContract> contracts) {
        final Map<String, Set<String>> versions = new HashMap<>();
        contracts.forEach(contract -> versions.computeIfAbsent(contract.name(), name -> new HashSet<>())
            .add(contract.specification().version()));
        final Set<String> shared = new HashSet<>();
        versions.forEach((name, found) -> {
            if (found.size() > 1) {
                shared.add(name);
            }
        });
        return new SpecificationKeys(shared);
    }

    /**
     * The key of a specification.
     *
     * @param specification the specification
     * @return its title, or its title and version if several contracts carry the title
     */
    public String key(final ApiSpecification specification) {
        return shared.contains(specification.name()) && !specification.version().isEmpty()
            ? specification.name() + " " + specification.version() : specification.name();
    }

    /**
     * The key of a contract.
     *
     * @param contract the contract
     * @return the key of its specification
     */
    public String key(final ApiContract contract) {
        return key(contract.specification());
    }
}
