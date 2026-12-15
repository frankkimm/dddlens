package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The specifications that can give a client whose generated interface is missing its operations, in the order they
 * are asked: first those the workspace entry of the application names under {@code consumesApis}, then those its
 * component in the catalogue consumes, and only if none of them describes the interface all known specifications.
 *
 * @param declared by application, the specifications under {@code consumesApis} of its workspace entry
 * @param catalog  by application, the specifications its component in the catalogue consumes
 * @param all      all known specifications, of the applications, the catalogue and the frontends
 */
public record ClientSpecifications(Map<String, List<ApiSpecification>> declared,
        Map<String, List<ApiSpecification>> catalog, List<ApiSpecification> all) {

    /** No specifications. */
    public static final ClientSpecifications NONE = new ClientSpecifications(null, null, null);

    /**
     * Copies.
     *
     * @param declared {@code null} becomes empty
     * @param catalog  {@code null} becomes empty
     * @param all      {@code null} becomes empty
     */
    public ClientSpecifications {
        declared = copy(declared);
        catalog = copy(catalog);
        all = all == null ? List.of() : List.copyOf(all);
    }

    /**
     * Only all known specifications, without precedence.
     *
     * @param all the specifications; {@code null} for none
     * @return the specifications
     */
    public static ClientSpecifications of(final List<ApiSpecification> all) {
        return new ClientSpecifications(null, null, all);
    }

    /**
     * The levels of an application, highest first.
     *
     * @param application name of the application
     * @return the specifications per level; a level may be empty
     */
    public List<List<ApiSpecification>> levels(final String application) {
        return List.of(declared.getOrDefault(application, List.of()), catalog.getOrDefault(application, List.of()),
            all);
    }

    private static Map<String, List<ApiSpecification>> copy(final Map<String, List<ApiSpecification>> source) {
        if (source == null) {
            return Map.of();
        }
        final Map<String, List<ApiSpecification>> result = new LinkedHashMap<>();
        source.forEach((key, value) -> result.put(key, value == null ? List.of() : List.copyOf(value)));
        return Collections.unmodifiableMap(result);
    }
}
