package de.kimmlingen.dddlens.domain.context;

import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.system.RelationKind;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Derives the relationships between the parts of an application from the uses between their types: every use of a
 * type of one part by a type of another is evidence that the using part is downstream of the used one. Uses of the
 * common part make a shared kernel; declared kinds apply to their pair; parts that use each other are reported.
 */
public final class PartitionRelationDerivation {

    /**
     * Result of the derivation.
     *
     * @param relations relationships, sorted
     * @param findings  mutual dependencies and declared relationships without use
     * @param errors    declarations naming unknown parts
     */
    public record Result(List<InternalPartitionRelation> relations, List<Finding> findings, List<String> errors) {

        /**
         * Copies the lists.
         *
         * @param relations relationships; {@code null} becomes empty
         * @param findings  findings; {@code null} becomes empty
         * @param errors    errors; {@code null} becomes empty
         */
        public Result {
            relations = relations == null ? List.of() : relations.stream().sorted().toList();
            findings = findings == null ? List.of() : List.copyOf(findings);
            errors = errors == null ? List.of() : List.copyOf(errors);
        }
    }

    /**
     * Derives the relationships.
     *
     * @param model       the model
     * @param assignments the parts of the types
     * @param declared    declared kinds of relationships
     * @return relationships, findings and errors
     */
    public Result derive(final ArchitectureModel model, final PartitionAssignments assignments,
            final List<DeclaredPartitionRelation> declared) {
        Objects.requireNonNull(model, "model");
        final List<String> errors = new ArrayList<>();
        for (final DeclaredPartitionRelation relation : declared) {
            for (final String name : List.of(relation.from(), relation.to())) {
                if (assignments.partition(name).isEmpty()) {
                    errors.add("contextRelations" + (relation.location().isEmpty() ? "" : " at "
                        + relation.location()) + ": unknown part " + name);
                }
            }
        }
        if (!errors.isEmpty() || !assignments.declared()) {
            return new Result(null, null, errors);
        }
        final SortedMap<String, SortedMap<String, List<UsageEvidence>>> pairs = new TreeMap<>();
        TypeUsages.of(model).all().forEach((from, used) -> used.forEach((to, kind) -> {
            final Optional<String> downstream = assignments.partitionOf(from);
            final Optional<String> upstream = assignments.partitionOf(to);
            if (downstream.isPresent() && upstream.isPresent() && !downstream.get().equals(upstream.get())) {
                pairs.computeIfAbsent(downstream.get(), key -> new TreeMap<>())
                    .computeIfAbsent(upstream.get(), key -> new ArrayList<>()).add(new UsageEvidence(from, to, kind));
            }
        }));
        final List<InternalPartitionRelation> relations = new ArrayList<>();
        final List<Finding> findings = new ArrayList<>();
        pairs.forEach((downstream, upstreams) -> upstreams.forEach((upstream, evidence) -> {
            final Optional<DeclaredPartitionRelation> declaration = declaration(declared, downstream, upstream);
            final boolean common = assignments.partition(upstream).map(Partition::common).orElse(false);
            final RelationKind kind = declaration.map(DeclaredPartitionRelation::kind)
                .orElse(common ? RelationKind.SHARED_KERNEL : null);
            relations.add(new InternalPartitionRelation(downstream, upstream, kind, declaration.isPresent(),
                evidence, false));
        }));
        for (final DeclaredPartitionRelation relation : declared) {
            if (!pairs.getOrDefault(relation.from(), new TreeMap<>()).containsKey(relation.to())) {
                relations.add(new InternalPartitionRelation(relation.from(), relation.to(), relation.kind(), true,
                    null, true));
                findings.add(Finding.of(FindingCategory.PARTITION_RELATION_UNUSED, null, relation.from(),
                    relation.to()));
            }
        }
        final Set<String> reported = new TreeSet<>();
        pairs.forEach((downstream, upstreams) -> upstreams.keySet().forEach(upstream -> {
            final boolean mutual = pairs.getOrDefault(upstream, new TreeMap<>()).containsKey(downstream);
            final String first = downstream.compareTo(upstream) < 0 ? downstream : upstream;
            final String second = first.equals(downstream) ? upstream : downstream;
            if (mutual && reported.add(first + "\n" + second)) {
                findings.add(Finding.of(FindingCategory.PARTITION_MUTUAL_DEPENDENCY, null, first, second));
            }
        }));
        return new Result(relations, findings, null);
    }

    private static Optional<DeclaredPartitionRelation> declaration(final List<DeclaredPartitionRelation> declared,
            final String downstream, final String upstream) {
        return declared.stream().filter(relation -> relation.from().equals(downstream)
            && relation.to().equals(upstream)).findFirst();
    }

    /**
     * Counts the evidence per pair of types, for reports that show only the first ones.
     *
     * @param relation a relationship
     * @return the number of distinct pairs of types
     */
    public static int pairs(final InternalPartitionRelation relation) {
        final Set<String> keys = new TreeSet<>();
        relation.evidence().forEach(evidence -> keys.add(evidence.from() + " " + evidence.to()));
        return keys.size();
    }
}
