package de.kimmlingen.dddlens.domain.context;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Parts of an application and the part of each considered type.
 *
 * @param kind       what the parts are
 * @param partitions the parts in the order of their declaration; one implicit part without declaration
 * @param byType     assignment per type; types without part (missing or ambiguous) are absent
 * @param declared   {@code true} if the application declares its parts
 */
public record PartitionAssignments(PartitionKind kind, List<Partition> partitions,
        SortedMap<TypeRef, PartitionAssignment> byType, boolean declared) {

    /**
     * Validates and normalises the components.
     *
     * @param kind       {@code null} becomes {@link PartitionKind#AREA}
     * @param partitions not empty
     * @param byType     assignments; {@code null} becomes empty
     * @param declared   declared
     */
    public PartitionAssignments {
        kind = kind == null ? PartitionKind.AREA : kind;
        Objects.requireNonNull(partitions, "partitions");
        if (partitions.isEmpty()) {
            throw new IllegalArgumentException("an application has at least one part");
        }
        partitions = List.copyOf(partitions);
        byType = Collections.unmodifiableSortedMap(byType == null ? new TreeMap<>() : new TreeMap<>(byType));
    }

    /**
     * Creates the single implicit part of an application without declaration; types carry no assignment then.
     *
     * @param name name of the application, e.g. the base package
     * @return the assignments
     */
    public static PartitionAssignments implicit(final String name) {
        return new PartitionAssignments(PartitionKind.AREA, List.of(new Partition(name.isBlank() ? "application"
            : sanitized(name), null, false, null, null, true)), null, false);
    }

    /**
     * Returns the part of a type.
     *
     * @param type the type
     * @return the name of its part, empty without assignment
     */
    public Optional<String> partitionOf(final TypeRef type) {
        return Optional.ofNullable(byType.get(type)).map(PartitionAssignment::partition);
    }

    /**
     * Returns a part by name.
     *
     * @param name the name
     * @return the part, empty if unknown
     */
    public Optional<Partition> partition(final String name) {
        return partitions.stream().filter(partition -> partition.name().equals(name)).findFirst();
    }

    /**
     * Returns the types of a part.
     *
     * @param name the name of the part
     * @return the types, sorted
     */
    public List<TypeRef> typesOf(final String name) {
        return byType.values().stream().filter(assignment -> assignment.partition().equals(name))
            .map(PartitionAssignment::type).toList();
    }

    private static String sanitized(final String name) {
        final String result = name.replaceAll("[^\\p{L}\\p{N} ._()\\-]", "-");
        return result.isBlank() ? "application" : result;
    }
}
