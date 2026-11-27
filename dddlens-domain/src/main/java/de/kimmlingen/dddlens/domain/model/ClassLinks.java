package de.kimmlingen.dddlens.domain.model;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Links between types declared in the configuration independently of the winning role: the aggregate whose identity
 * an aggregate shares, the aggregates a read model is projected from and the aggregates a port reads or writes.
 *
 * @param identityOf   aggregate whose identity a type shares, by type
 * @param projectionOf aggregates a type is projected from, by type
 * @param readsFrom    aggregates a type reads, by type
 * @param writesTo     aggregates a type writes, by type
 */
public record ClassLinks(SortedMap<TypeRef, TypeRef> identityOf, SortedMap<TypeRef, SortedSet<TypeRef>> projectionOf,
        SortedMap<TypeRef, SortedSet<TypeRef>> readsFrom, SortedMap<TypeRef, SortedSet<TypeRef>> writesTo) {

    private static final ClassLinks NONE = new ClassLinks(null, null, null, null);

    /**
     * Copies the maps and makes them unmodifiable.
     *
     * @param identityOf   shared identities; {@code null} becomes empty
     * @param projectionOf projection sources; {@code null} becomes empty
     * @param readsFrom    read aggregates; {@code null} becomes empty
     * @param writesTo     written aggregates; {@code null} becomes empty
     */
    public ClassLinks {
        identityOf = Collections.unmodifiableSortedMap(identityOf == null ? new TreeMap<>()
            : new TreeMap<>(identityOf));
        projectionOf = copy(projectionOf);
        readsFrom = copy(readsFrom);
        writesTo = copy(writesTo);
    }

    /**
     * Links without any entry.
     *
     * @return the empty links
     */
    public static ClassLinks none() {
        return NONE;
    }

    /**
     * Returns the aggregates linked to a type in one of the maps.
     *
     * @param links the map
     * @param type  the type
     * @return the aggregates, empty if none
     */
    static SortedSet<TypeRef> of(final Map<TypeRef, SortedSet<TypeRef>> links, final TypeRef type) {
        return links.getOrDefault(Objects.requireNonNull(type, "type"), Collections.emptySortedSet());
    }

    private static SortedMap<TypeRef, SortedSet<TypeRef>> copy(final Map<TypeRef, SortedSet<TypeRef>> links) {
        final SortedMap<TypeRef, SortedSet<TypeRef>> result = new TreeMap<>();
        if (links != null) {
            links.forEach((type, targets) -> result.put(type,
                Collections.unmodifiableSortedSet(new TreeSet<>(targets))));
        }
        return Collections.unmodifiableSortedMap(result);
    }
}
