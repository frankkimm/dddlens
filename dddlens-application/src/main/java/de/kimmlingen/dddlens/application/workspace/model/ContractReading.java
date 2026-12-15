package de.kimmlingen.dddlens.application.workspace.model;

import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.catalog.Catalog;
import de.kimmlingen.dddlens.domain.system.ContractSources;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The specifications a run read for the contracts of the system, and how it reads those the catalogue defines, which
 * is only known once the deliveries and the catalogue are gathered.
 *
 * @param provided the specifications under {@code apis}, by application
 * @param consumed the specifications under {@code consumesApis}, by application
 * @param catalog  reads the specifications the interface entries of a catalogue define
 */
public record ContractReading(Map<String, List<ApiSpecification>> provided,
        Map<String, List<ApiSpecification>> consumed,
        Function<Catalog, List<ContractSources.CatalogSpecification>> catalog) {

    /** Nothing read. */
    public static final ContractReading NONE = new ContractReading(null, null, null);

    /**
     * Copies.
     *
     * @param provided {@code null} becomes empty
     * @param consumed {@code null} becomes empty
     * @param catalog  {@code null} reads nothing
     */
    public ContractReading {
        // the order of the workspace stays, so that the outputs do not depend on the order of a hash map
        provided = provided == null ? Map.of() : java.util.Collections.unmodifiableMap(
            new java.util.LinkedHashMap<>(provided));
        consumed = consumed == null ? Map.of() : java.util.Collections.unmodifiableMap(
            new java.util.LinkedHashMap<>(consumed));
        catalog = catalog == null ? entries -> List.of() : catalog;
    }

    /**
     * Creates the reading of the specifications under {@code apis} only.
     *
     * @param provided the specifications under {@code apis}, by application
     * @return the reading
     */
    public static ContractReading provided(final Map<String, List<ApiSpecification>> provided) {
        return new ContractReading(provided, null, null);
    }

    /**
     * All descriptions the workspace names for its applications, under {@code apis} and {@code consumesApis}, by
     * application; the channels of the code are assigned to the channels of all of them.
     *
     * @return the descriptions by application, those under {@code apis} first
     */
    public Map<String, List<ApiSpecification>> all() {
        final Map<String, List<ApiSpecification>> result = new java.util.LinkedHashMap<>();
        provided.forEach((application, own) -> result.computeIfAbsent(application, key -> new java.util.ArrayList<>())
            .addAll(own));
        consumed.forEach((application, own) -> result.computeIfAbsent(application, key -> new java.util.ArrayList<>())
            .addAll(own));
        return result;
    }

    /**
     * The sources of the contracts with the specifications of a catalogue.
     *
     * @param entries the catalogue of the system
     * @return the sources
     */
    public ContractSources sources(final Catalog entries) {
        return new ContractSources(provided, consumed, entries == null ? List.of() : catalog.apply(entries));
    }
}
