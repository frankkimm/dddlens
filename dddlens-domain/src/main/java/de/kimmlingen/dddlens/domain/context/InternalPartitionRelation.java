package de.kimmlingen.dddlens.domain.context;

import de.kimmlingen.dddlens.domain.system.RelationKind;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Relationship between two parts of one application: the downstream part uses the upstream one.
 *
 * @param downstream   name of the using part
 * @param upstream     name of the used part
 * @param kind         kind of the relationship; {@code null} if neither declared nor a shared kernel
 * @param declared     {@code true} if the kind is declared
 * @param evidence     uses of types of the upstream part by types of the downstream part, sorted
 * @param declaredOnly {@code true} if the relationship is declared but not backed by any use
 */
public record InternalPartitionRelation(String downstream, String upstream, RelationKind kind, boolean declared,
        List<UsageEvidence> evidence, boolean declaredOnly) implements Comparable<InternalPartitionRelation> {

    private static final Comparator<InternalPartitionRelation> ORDER = Comparator
        .comparing(InternalPartitionRelation::downstream).thenComparing(InternalPartitionRelation::upstream);

    /**
     * Validates the components.
     *
     * @param downstream   not {@code null}
     * @param upstream     not {@code null}
     * @param kind         kind or {@code null}
     * @param declared     declared
     * @param evidence     evidence; {@code null} becomes empty; sorted
     * @param declaredOnly declared only
     */
    public InternalPartitionRelation {
        Objects.requireNonNull(downstream, "downstream");
        Objects.requireNonNull(upstream, "upstream");
        evidence = evidence == null ? List.of() : evidence.stream().sorted().toList();
    }

    /**
     * Orders by downstream and upstream part.
     *
     * @param other other relationship
     * @return the order
     */
    @Override
    public int compareTo(final InternalPartitionRelation other) {
        return ORDER.compare(this, other);
    }
}
