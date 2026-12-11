package de.kimmlingen.dddlens.domain.api;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Assigns the specifications of a frontend to the applications that serve them: a specification belongs to the
 * application whose endpoints cover most of its operations (same verb, same shape of the path), at least half of
 * them; a few operations of another system that happen to have the shape of an endpoint do not make it the owner. A
 * specification no application covers that far belongs to the only application of the prefixes, if there is exactly
 * one; otherwise to none, key {@link #UNASSIGNED}.
 */
public final class SpecificationOwners {

    /** Key of the specifications no application serves. */
    public static final String UNASSIGNED = "";

    private SpecificationOwners() {
    }

    /**
     * Assigns specifications.
     *
     * @param specifications the specifications of the frontend
     * @param endpoints      the endpoints per application
     * @param prefixes       which application serves which prefix
     * @return the specifications per application, in the order of the specifications
     */
    public static Map<String, List<ApiSpecification>> assign(final List<ApiSpecification> specifications,
            final Map<String, List<ApiEndpoint>> endpoints, final List<PrefixMapping> prefixes) {
        final List<String> prefixApplications = prefixes.stream().map(PrefixMapping::application).distinct().toList();
        final Map<String, List<ApiSpecification>> owners = new LinkedHashMap<>();
        for (final ApiSpecification specification : specifications) {
            String owner = null;
            long best = 0;
            for (final Map.Entry<String, List<ApiEndpoint>> application : endpoints.entrySet()) {
                final long covered = specification.operations().stream()
                    .filter(operation -> covers(application.getValue(), operation)).count();
                if (covered > best && covered * 2 >= specification.operations().size()) {
                    best = covered;
                    owner = application.getKey();
                }
            }
            if (owner == null) {
                owner = prefixApplications.size() == 1 ? prefixApplications.getFirst() : UNASSIGNED;
            }
            owners.computeIfAbsent(owner, key -> new ArrayList<>()).add(specification);
        }
        return owners;
    }

    private static boolean covers(final List<ApiEndpoint> endpoints, final ApiOperation operation) {
        final String shape = ApiPaths.shape(ApiPaths.normalise(operation.path()));
        return endpoints.stream().anyMatch(endpoint -> endpoint.verb().equals(operation.verb())
            && ApiPaths.shape(ApiPaths.normalise(endpoint.path())).equals(shape));
    }
}
