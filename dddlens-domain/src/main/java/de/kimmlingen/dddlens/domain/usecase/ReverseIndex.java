package de.kimmlingen.dddlens.domain.usecase;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The views turned around: per table, per external system and per channel the use cases reaching it.
 */
public final class ReverseIndex {

    private ReverseIndex() {
    }

    /**
     * Returns the use cases per endpoint of one kind.
     *
     * @param views the views
     * @param kind  kind of endpoint, e.g. {@link EndpointKind#TABLE}
     * @return per name of an endpoint the names of the use cases reaching it, both sorted
     */
    public static SortedMap<String, SortedSet<String>> of(final List<UseCaseView> views, final EndpointKind kind) {
        final SortedMap<String, SortedSet<String>> index = new TreeMap<>();
        for (final UseCaseView view : views) {
            view.endpoints().stream().filter(endpoint -> endpoint.kind() == kind)
                .forEach(endpoint -> index.computeIfAbsent(endpoint.name(), key -> new TreeSet<>())
                    .add(view.entry().name()));
        }
        index.replaceAll((name, useCases) -> Collections.unmodifiableSortedSet(useCases));
        return Collections.unmodifiableSortedMap(index);
    }

    /**
     * Returns the use cases touching more than one part of a partitioned application.
     *
     * @param views the views
     * @return per use case the parts it touches, only those with two or more
     */
    public static SortedMap<String, SortedSet<String>> severalParts(final List<UseCaseView> views) {
        final SortedMap<String, SortedSet<String>> result = new TreeMap<>();
        for (final UseCaseView view : views) {
            if (view.parts().size() > 1) {
                result.put(view.entry().name(), Collections.unmodifiableSortedSet(new TreeSet<>(view.parts())));
            }
        }
        return Collections.unmodifiableSortedMap(result);
    }

    /**
     * Tells whether any view reaches an endpoint of a kind.
     *
     * @param views the views
     * @param kind  kind of endpoint
     * @return {@code true} if the index of the kind is not empty
     */
    public static boolean any(final List<UseCaseView> views, final EndpointKind kind) {
        return !of(views, kind).isEmpty();
    }

    /**
     * Returns the use cases per endpoint for all kinds at once.
     *
     * @param views the views
     * @return per kind the index
     */
    public static Map<EndpointKind, SortedMap<String, SortedSet<String>>> all(final List<UseCaseView> views) {
        final Map<EndpointKind, SortedMap<String, SortedSet<String>>> all = new java.util.EnumMap<>(
            EndpointKind.class);
        for (final EndpointKind kind : EndpointKind.values()) {
            all.put(kind, of(views, kind));
        }
        return all;
    }
}
