package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The specifications a run read for the contracts of the system, by where they are named.
 *
 * @param provided the specifications under {@code apis}, by the application that offers them
 * @param consumed the specifications under {@code consumesApis}, by the application that uses them
 * @param catalog  the specifications the interface entries of the catalogue define
 */
public record ContractSources(Map<String, List<ApiSpecification>> provided,
        Map<String, List<ApiSpecification>> consumed, List<CatalogSpecification> catalog) {

    /** No specifications. */
    public static final ContractSources NONE = new ContractSources(null, null, null);

    /**
     * Copies.
     *
     * @param provided {@code null} becomes empty
     * @param consumed {@code null} becomes empty
     * @param catalog  {@code null} becomes empty
     */
    public ContractSources {
        provided = provided == null ? Map.of() : copy(provided);
        consumed = consumed == null ? Map.of() : copy(consumed);
        catalog = catalog == null ? List.of() : List.copyOf(catalog);
    }

    private static Map<String, List<ApiSpecification>> copy(final Map<String, List<ApiSpecification>> source) {
        final Map<String, List<ApiSpecification>> result = new LinkedHashMap<>();
        source.forEach((key, value) -> result.put(key, List.copyOf(value)));
        return java.util.Collections.unmodifiableMap(result);
    }

    /**
     * Returns these sources with the specifications of the catalogue.
     *
     * @param entries the specifications of the catalogue
     * @return the sources
     */
    public ContractSources withCatalog(final List<CatalogSpecification> entries) {
        return new ContractSources(provided, consumed, entries);
    }

    /**
     * The specification an interface entry of the catalogue defines.
     *
     * @param entity        the name of the entry
     * @param file          the file of the catalogue that holds it
     * @param specification the specification read from its definition
     * @param providers     the components of the catalogue that provide it ({@code providesApis})
     */
    public record CatalogSpecification(String entity, String file, ApiSpecification specification,
            List<String> providers) {

        /**
         * Validates and copies.
         *
         * @param entity        not {@code null}
         * @param file          {@code null} becomes empty
         * @param specification not {@code null}
         * @param providers     {@code null} becomes empty
         */
        public CatalogSpecification {
            Objects.requireNonNull(entity, "entity");
            Objects.requireNonNull(specification, "specification");
            file = file == null ? "" : file;
            providers = providers == null ? List.of() : List.copyOf(providers);
        }
    }
}
