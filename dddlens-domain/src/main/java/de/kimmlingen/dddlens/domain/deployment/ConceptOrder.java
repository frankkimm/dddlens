package de.kimmlingen.dddlens.domain.deployment;

import java.util.List;

/**
 * Order in which resources are shown, by what they mean: workloads first, then what reaches them, their configuration,
 * scaling, rules and the rest.
 */
final class ConceptOrder {

    private static final List<Class<? extends ResourceConcept>> ORDER = List.of(ResourceConcept.Workload.class,
        ResourceConcept.ServiceEndpoint.class, ResourceConcept.Access.class, ResourceConcept.ConnectionRule.class,
        ResourceConcept.ConfigSource.class, ResourceConcept.SecretRef.class, ResourceConcept.Storage.class,
        ResourceConcept.Scaling.class, ResourceConcept.NetworkRule.class, ResourceConcept.CallPermission.class,
        ResourceConcept.ExternalAccess.class, ResourceConcept.Described.class);

    private ConceptOrder() {
    }

    /**
     * Rank of a concept; resources without one come last.
     *
     * @param concept the concept or {@code null}
     * @return the rank
     */
    static int of(final ResourceConcept concept) {
        return concept == null ? ORDER.size() : ORDER.indexOf(concept.getClass());
    }
}
