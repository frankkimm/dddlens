package de.kimmlingen.dddlens.domain.context;

import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Derives which parts of an application use concepts of other systems: a type in scope that uses a type declared as
 * foreign concept, through a field, a signature, a call, a supertype or the details of its role, is the evidence.
 * The declared types themselves are no evidence. A declared type nobody uses is reported.
 */
public final class ConceptualDependencyDerivation {

    /**
     * Result of the derivation.
     *
     * @param dependencies dependencies per part and owner, sorted
     * @param findings     declared types without use
     * @param errors       declarations naming unknown types or one type twice
     */
    public record Result(List<ConceptualDependency> dependencies, List<Finding> findings, List<String> errors) {

        /**
         * Copies the lists.
         *
         * @param dependencies dependencies; {@code null} becomes empty
         * @param findings     findings; {@code null} becomes empty
         * @param errors       errors; {@code null} becomes empty
         */
        public Result {
            dependencies = dependencies == null ? List.of() : dependencies.stream().sorted().toList();
            findings = findings == null ? List.of() : List.copyOf(findings);
            errors = errors == null ? List.of() : List.copyOf(errors);
        }
    }

    /**
     * Derives the dependencies.
     *
     * @param model       the model
     * @param assignments the parts of the types
     * @param concepts    declared foreign concepts
     * @return dependencies, findings and errors
     */
    public Result derive(final ArchitectureModel model, final PartitionAssignments assignments,
            final List<ForeignConcept> concepts) {
        final List<String> errors = new ArrayList<>();
        final Map<TypeRef, String> owners = new HashMap<>();
        for (final ForeignConcept concept : concepts) {
            final String at = "foreignConcepts " + concept.owner() + (concept.location().isEmpty() ? ""
                : " at " + concept.location()) + ": ";
            for (final TypeRef type : concept.types()) {
                if (!model.types().containsKey(type)) {
                    errors.add(at + "unknown type " + type.qualifiedName());
                } else {
                    final String other = owners.putIfAbsent(type, concept.owner());
                    if (other != null && !other.equals(concept.owner())) {
                        errors.add(at + type.qualifiedName() + " is already a concept of " + other);
                    }
                }
            }
        }
        if (!errors.isEmpty() || concepts.isEmpty()) {
            return new Result(null, null, errors);
        }
        final SortedMap<String, SortedMap<String, Entry>> grouped = new TreeMap<>();
        final SortedSet<TypeRef> used = new TreeSet<>();
        TypeUsages.of(model).all().forEach((from, targets) -> {
            if (owners.containsKey(from) || !model.scope().requiresRole(from) && !model.roles().containsKey(from)) {
                return;
            }
            targets.keySet().stream().filter(owners::containsKey).forEach(to -> {
                used.add(to);
                final String partition = assignments.declared() ? assignments.partitionOf(from).orElse("") : "";
                final Entry entry = grouped.computeIfAbsent(owners.get(to), key -> new TreeMap<>())
                    .computeIfAbsent(partition, key -> new Entry(new TreeSet<>(), new TreeSet<>()));
                entry.concepts().add(to);
                entry.users().add(from);
            });
        });
        final List<ConceptualDependency> dependencies = new ArrayList<>();
        grouped.forEach((owner, parts) -> parts.forEach((partition, entry) -> dependencies.add(
            new ConceptualDependency(partition.isEmpty() ? null : partition, owner, entry.concepts(), entry.users()))));
        final List<Finding> findings = new ArrayList<>();
        new TreeMap<>(owners).forEach((type, owner) -> {
            if (!used.contains(type)) {
                findings.add(Finding.of(FindingCategory.FOREIGN_CONCEPT_UNUSED, type, type.qualifiedName(), owner));
            }
        });
        return new Result(dependencies, findings, null);
    }

    /**
     * Returns the owner of a type declared as foreign concept.
     *
     * @param concepts declared concepts
     * @param type     the type
     * @return the owner, empty if the type is no foreign concept
     */
    public static Optional<String> ownerOf(final List<ForeignConcept> concepts, final TypeRef type) {
        return concepts.stream().filter(concept -> concept.types().contains(type)).map(ForeignConcept::owner)
            .findFirst();
    }

    /**
     * Used concepts and their users of one part and owner while collecting.
     */
    private record Entry(SortedSet<TypeRef> concepts, SortedSet<TypeRef> users) {
    }
}
