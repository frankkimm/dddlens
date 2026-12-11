package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.OperationMatch;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;

/**
 * Matches the operations of a client with the operations of offered interfaces by HTTP method and normalized path.
 */
public final class InterfaceMatcher {

    private InterfaceMatcher() {
    }

    /**
     * Matches a client against offered interfaces.
     *
     * @param client     the client
     * @param candidates offered interfaces to consider, of any application
     * @param prefixes   path prefix per offering application, put in front of its paths; may return {@code null}
     * @return hits per application and interface, and the client operations with endpoint that hit nothing
     */
    public static Result match(final UsedInterface client, final Collection<OfferedInterface> candidates,
            final Function<String, String> prefixes) {
        final Map<Key, List<Target>> index = new LinkedHashMap<>();
        for (final OfferedInterface offered : candidates) {
            final String prefix = prefixes.apply(offered.application());
            for (final Operation operation : offered.operations()) {
                // Pages of a web user interface are not called by programs; an endpoint of a generated interface
                // has no path yet to match.
                if (operation.http() != null && !operation.http().page() && !operation.http().generated()) {
                    index.computeIfAbsent(key(prefix, operation.http()), key -> new ArrayList<>())
                        .add(new Target(offered, operation));
                }
            }
        }
        final Map<String, Map<OfferedInterface, List<OperationMatch>>> hits = new TreeMap<>();
        final Map<String, Set<String>> hitOperations = new TreeMap<>();
        final List<Operation> withEndpoint = new ArrayList<>();
        for (final Operation operation : client.operations()) {
            if (operation.http() == null) {
                continue;
            }
            withEndpoint.add(operation);
            final List<Target> targets = new ArrayList<>(index.getOrDefault(key(null, operation.http()), List.of()));
            if (!HttpEndpoint.ANY.equals(operation.http().method())) {
                // An endpoint declared without HTTP method answers every method.
                targets.addAll(index.getOrDefault(key(null, new HttpEndpoint(HttpEndpoint.ANY, null,
                    operation.http().path())), List.of()));
            }
            for (final Target target : targets) {
                final String application = target.offered().application();
                hits.computeIfAbsent(application, name -> new TreeMap<>(Comparator
                    .comparing((OfferedInterface offered) -> offered.type().qualifiedName())
                    .thenComparing(offered -> offered.adapter().qualifiedName())))
                    .computeIfAbsent(target.offered(), offered -> new ArrayList<>())
                    .add(new OperationMatch(operation.http().method(), operation.http().path(), operation.name(),
                        target.operation().name()));
                hitOperations.computeIfAbsent(application, name -> new TreeSet<>()).add(signature(operation));
            }
        }
        return new Result(hits, withEndpoint, hitOperations);
    }

    private static Key key(final String prefix, final HttpEndpoint endpoint) {
        return new Key(endpoint.method(), PathTemplate.of(prefix, endpoint.path()));
    }

    private static String signature(final Operation operation) {
        return operation.name() + " " + operation.http().method() + " " + operation.http().path();
    }

    private record Key(String method, PathTemplate path) {
    }

    private record Target(OfferedInterface offered, Operation operation) {
    }

    /**
     * Result of a match.
     *
     * @param hits          per application (sorted by name) the hit interfaces with the matching operations
     * @param withEndpoint  client operations that declare an HTTP endpoint
     * @param hitOperations per application the client operations that hit it
     */
    public record Result(Map<String, Map<OfferedInterface, List<OperationMatch>>> hits, List<Operation> withEndpoint,
            Map<String, Set<String>> hitOperations) {

        /**
         * Names of the applications hit, sorted.
         *
         * @return the names
         */
        public Set<String> applications() {
            return hits.keySet();
        }

        /**
         * Client operations with endpoint that do not hit an application.
         *
         * @param application the application
         * @return the operations, as texts {@code name METHOD /path}
         */
        public List<String> unmatchedFor(final String application) {
            final Set<String> hit = hitOperations.getOrDefault(application, Set.of());
            return withEndpoint.stream().map(InterfaceMatcher::signature).filter(text -> !hit.contains(text))
                .toList();
        }
    }
}
