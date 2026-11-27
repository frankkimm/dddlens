package de.kimmlingen.dddlens.domain.context;

import java.util.List;
import java.util.Objects;

/**
 * How an application is divided: its parts with the part of each type, the relationships between the parts, the
 * declared concepts of other systems and which parts use them.
 *
 * @param assignments  the parts and the part of each type
 * @param relations    relationships between the parts, sorted
 * @param concepts     declared concepts of other systems
 * @param dependencies uses of these concepts per part, sorted
 */
public record Partitioning(PartitionAssignments assignments, List<InternalPartitionRelation> relations,
        List<ForeignConcept> concepts, List<ConceptualDependency> dependencies) {

    /** Partitioning of an application that declares nothing. */
    public static final Partitioning NONE = new Partitioning(PartitionAssignments.implicit("application"), null,
        null, null);

    /**
     * Validates and normalises the components.
     *
     * @param assignments  not {@code null}
     * @param relations    relationships; {@code null} becomes empty
     * @param concepts     concepts; {@code null} becomes empty
     * @param dependencies dependencies; {@code null} becomes empty
     */
    public Partitioning {
        Objects.requireNonNull(assignments, "assignments");
        relations = relations == null ? List.of() : relations.stream().sorted().toList();
        concepts = concepts == null ? List.of() : List.copyOf(concepts);
        dependencies = dependencies == null ? List.of() : dependencies.stream().sorted().toList();
    }

    /**
     * Tells whether the application declares its parts.
     *
     * @return {@code true} with declared parts
     */
    public boolean declared() {
        return assignments.declared();
    }
}
