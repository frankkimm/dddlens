package de.kimmlingen.dddlens.domain.model;

import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.context.Partitioning;
import de.kimmlingen.dddlens.domain.module.ModuleFacts;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.finding.Severity;
import de.kimmlingen.dddlens.domain.process.ProcessFacts;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Model of an application: types, effective roles, relations, findings and the adapters at its edges. Root of the
 * dddlens model.
 *
 * @param types      types of the analysed application, sorted by name
 * @param roles      effective roles per type; only types with at least one role
 * @param relations  relations between types of the model
 * @param findings   findings of model building
 * @param scope      scope of the analysis
 * @param adapters   adapters, interfaces and persistence at the edges of the application
 * @param placements   layer and module of the types of the model and of the adapters, sorted by type
 * @param partitioning parts of the application, the part of each type, relationships between the parts and concepts
 *                     of other systems
 * @param modules      the Maven modules of the application with their layers and dependencies
 * @param code         key figures of its code, collected while reading its sources; {@code null} if unknown, e.g.
 *                     when only archives were read
 * @param processes    its business processes with their versions and the code that performs them
 */
public record ArchitectureModel(SortedMap<TypeRef, TypeInfo> types, SortedMap<TypeRef, ResolvedRoles> roles,
        SortedSet<Relation> relations, SortedSet<Finding> findings, Scope scope, AdapterModel adapters,
        SortedMap<TypeRef, TypePlacement> placements, Partitioning partitioning, ModuleFacts modules,
        CodeFacts code, ProcessFacts processes) {

    /**
     * Validates the invariants and makes all collections unmodifiable: every type with a role and every relation end
     * belongs to the model.
     *
     * @param types      types
     * @param roles      roles; empty role sets are dropped
     * @param relations  relations; {@code null} becomes empty
     * @param findings   findings; {@code null} becomes empty
     * @param scope      scope; {@code null} becomes empty
     * @param adapters   adapters; {@code null} becomes empty
     * @param placements placements; {@code null} becomes empty
     * @param partitioning partitioning; {@code null} becomes {@link Partitioning#NONE}
     * @param modules      modules; {@code null} becomes {@link ModuleFacts#NONE}
     * @param code         figures or {@code null}
     * @param processes    processes; {@code null} becomes {@link ProcessFacts#NONE}
     */
    public ArchitectureModel {
        Objects.requireNonNull(types, "types");
        Objects.requireNonNull(roles, "roles");
        final SortedMap<TypeRef, ResolvedRoles> nonEmptyRoles = new TreeMap<>();
        for (final var entry : roles.entrySet()) {
            if (!entry.getValue().isEmpty()) {
                if (!types.containsKey(entry.getKey())) {
                    throw new IllegalArgumentException("role for unknown type " + entry.getKey());
                }
                nonEmptyRoles.put(entry.getKey(), entry.getValue());
            }
        }
        final SortedSet<Relation> sortedRelations = new TreeSet<>(relations == null ? List.of() : relations);
        for (final Relation relation : sortedRelations) {
            if (!types.containsKey(relation.from()) || !types.containsKey(relation.to())) {
                throw new IllegalArgumentException("relation with unknown type " + relation);
            }
        }
        types = Collections.unmodifiableSortedMap(new TreeMap<>(types));
        roles = Collections.unmodifiableSortedMap(nonEmptyRoles);
        relations = Collections.unmodifiableSortedSet(sortedRelations);
        findings = Collections.unmodifiableSortedSet(new TreeSet<>(findings == null ? List.of() : findings));
        scope = scope == null ? Scope.empty() : scope;
        adapters = adapters == null ? AdapterModel.empty() : adapters;
        placements = Collections.unmodifiableSortedMap(
            placements == null ? new TreeMap<>() : new TreeMap<>(placements));
        partitioning = partitioning == null ? Partitioning.NONE : partitioning;
        modules = modules == null ? ModuleFacts.NONE : modules;
        processes = processes == null ? ProcessFacts.NONE : processes;
    }

    /**
     * Creates a model without processes.
     *
     * @param types        types
     * @param roles        roles
     * @param relations    relations
     * @param findings     findings
     * @param scope        scope
     * @param adapters     adapters
     * @param placements   placements
     * @param partitioning partitioning
     * @param modules      modules
     * @param code         figures or {@code null}
     */
    public ArchitectureModel(final SortedMap<TypeRef, TypeInfo> types, final SortedMap<TypeRef, ResolvedRoles> roles,
            final SortedSet<Relation> relations, final SortedSet<Finding> findings, final Scope scope,
            final AdapterModel adapters, final SortedMap<TypeRef, TypePlacement> placements,
            final Partitioning partitioning, final ModuleFacts modules, final CodeFacts code) {
        this(types, roles, relations, findings, scope, adapters, placements, partitioning, modules, code, null);
    }

    /**
     * Returns this model with its processes.
     *
     * @param newProcesses the processes
     * @return the model with the processes
     */
    public ArchitectureModel withProcesses(final ProcessFacts newProcesses) {
        return new ArchitectureModel(types, roles, relations, findings, scope, adapters, placements, partitioning,
            modules, code, newProcesses);
    }

    /**
     * Creates a model whose code figures are unknown.
     *
     * @param types        types
     * @param roles        roles
     * @param relations    relations
     * @param findings     findings
     * @param scope        scope
     * @param adapters     adapters
     * @param placements   placements
     * @param partitioning partitioning
     * @param modules      modules
     */
    public ArchitectureModel(final SortedMap<TypeRef, TypeInfo> types, final SortedMap<TypeRef, ResolvedRoles> roles,
            final SortedSet<Relation> relations, final SortedSet<Finding> findings, final Scope scope,
            final AdapterModel adapters, final SortedMap<TypeRef, TypePlacement> placements,
            final Partitioning partitioning, final ModuleFacts modules) {
        this(types, roles, relations, findings, scope, adapters, placements, partitioning, modules, null);
    }

    /**
     * Returns this model with the key figures of its code.
     *
     * @param newCode the figures; {@code null} if unknown
     * @return the model with the figures
     */
    public ArchitectureModel withCode(final CodeFacts newCode) {
        return new ArchitectureModel(types, roles, relations, findings, scope, adapters, placements, partitioning,
            modules, newCode, processes);
    }

    /**
     * Creates a model without Maven modules.
     *
     * @param types        types
     * @param roles        roles
     * @param relations    relations
     * @param findings     findings
     * @param scope        scope
     * @param adapters     adapters
     * @param placements   placements
     * @param partitioning partitioning
     */
    public ArchitectureModel(final SortedMap<TypeRef, TypeInfo> types, final SortedMap<TypeRef, ResolvedRoles> roles,
            final SortedSet<Relation> relations, final SortedSet<Finding> findings, final Scope scope,
            final AdapterModel adapters, final SortedMap<TypeRef, TypePlacement> placements,
            final Partitioning partitioning) {
        this(types, roles, relations, findings, scope, adapters, placements, partitioning, null);
    }

    /**
     * Creates a model without declared parts.
     *
     * @param types      types
     * @param roles      roles
     * @param relations  relations
     * @param findings   findings
     * @param scope      scope
     * @param adapters   adapters
     * @param placements placements
     */
    public ArchitectureModel(final SortedMap<TypeRef, TypeInfo> types, final SortedMap<TypeRef, ResolvedRoles> roles,
            final SortedSet<Relation> relations, final SortedSet<Finding> findings, final Scope scope,
            final AdapterModel adapters, final SortedMap<TypeRef, TypePlacement> placements) {
        this(types, roles, relations, findings, scope, adapters, placements, null);
    }

    /**
     * Creates a model without placements.
     *
     * @param types     types
     * @param roles     roles
     * @param relations relations
     * @param findings  findings
     * @param scope     scope
     * @param adapters  adapters
     */
    public ArchitectureModel(final SortedMap<TypeRef, TypeInfo> types, final SortedMap<TypeRef, ResolvedRoles> roles,
            final SortedSet<Relation> relations, final SortedSet<Finding> findings, final Scope scope,
            final AdapterModel adapters) {
        this(types, roles, relations, findings, scope, adapters, null);
    }

    /**
     * Returns this model with the layer and module of its types.
     *
     * @param newPlacements placements by type
     * @return the model with the placements
     */
    public ArchitectureModel withPlacements(final SortedMap<TypeRef, TypePlacement> newPlacements) {
        return new ArchitectureModel(types, roles, relations, findings, scope, adapters, newPlacements, partitioning,
            modules, code, processes);
    }

    /**
     * Creates a model without adapter information.
     *
     * @param types     types
     * @param roles     roles
     * @param relations relations
     * @param findings  findings
     * @param scope     scope
     */
    public ArchitectureModel(final SortedMap<TypeRef, TypeInfo> types, final SortedMap<TypeRef, ResolvedRoles> roles,
            final SortedSet<Relation> relations, final SortedSet<Finding> findings, final Scope scope) {
        this(types, roles, relations, findings, scope, null, null);
    }

    /**
     * Returns the types with the given effective role, sorted.
     *
     * @param role the role
     * @return the types
     */
    public List<TypeRef> typesWithRole(final Role role) {
        return roles.entrySet().stream().filter(entry -> entry.getValue().has(role)).map(java.util.Map.Entry::getKey)
            .toList();
    }

    /**
     * Returns the aggregate roots, sorted.
     *
     * @return the aggregate roots
     */
    public List<TypeRef> aggregates() {
        return typesWithRole(Role.AGGREGATE_ROOT);
    }

    /**
     * Tells whether the application has a domain layer, i.e. at least one aggregate root.
     *
     * @return {@code true} if there is an aggregate root
     */
    public boolean hasDomainLayer() {
        return !aggregates().isEmpty();
    }

    /**
     * Returns the roles of a type.
     *
     * @param type the type
     * @return the roles; empty roles if the type has none
     */
    public ResolvedRoles rolesOf(final TypeRef type) {
        return roles.getOrDefault(type, new ResolvedRoles(null, null));
    }

    /**
     * Returns the relations of the given kinds, sorted.
     *
     * @param kinds the kinds
     * @return the relations
     */
    public List<Relation> relationsOf(final Collection<RelationKind> kinds) {
        return relations.stream().filter(relation -> kinds.contains(relation.kind())).toList();
    }

    /**
     * Returns this model with further findings, e.g. those raised while rendering.
     *
     * @param additional further findings; duplicates of existing findings are dropped
     * @return the model with all findings
     */
    public ArchitectureModel withFindings(final Collection<Finding> additional) {
        final SortedSet<Finding> all = new TreeSet<>(findings);
        all.addAll(additional);
        return new ArchitectureModel(types, roles, relations, all, scope, adapters, placements, partitioning,
            modules, code, processes);
    }

    /**
     * Returns this model with the findings of some kinds replaced, e.g. those of a binding done again.
     *
     * @param categories  the kinds of findings to drop
     * @param replacement the findings instead
     * @return the model with the replaced findings
     */
    public ArchitectureModel withFindingsReplaced(final Set<FindingCategory> categories,
            final Collection<Finding> replacement) {
        final SortedSet<Finding> all = new TreeSet<>(findings);
        all.removeIf(finding -> categories.contains(finding.category()));
        all.addAll(replacement);
        return new ArchitectureModel(types, roles, relations, all, scope, adapters, placements, partitioning,
            modules, code, processes);
    }

    /**
     * Returns this model with the adapters at the edges of the application.
     *
     * @param adapterModel adapters, interfaces and persistence
     * @return the model with the adapter information
     */
    public ArchitectureModel withAdapters(final AdapterModel adapterModel) {
        return new ArchitectureModel(types, roles, relations, findings, scope, adapterModel, placements, partitioning,
            modules, code, processes);
    }

    /**
     * Tells whether there is a finding with severity {@link Severity#ERROR}.
     *
     * @return {@code true} if there are errors
     */
    /**
     * Returns this model with its partitioning.
     *
     * @param newPartitioning the partitioning
     * @return the model with the partitioning
     */
    public ArchitectureModel withPartitioning(final Partitioning newPartitioning) {
        return new ArchitectureModel(types, roles, relations, findings, scope, adapters, placements, newPartitioning,
            modules, code, processes);
    }

    /**
     * Returns this model with its Maven modules.
     *
     * @param newModules the modules
     * @return the model with the modules
     */
    public ArchitectureModel withModules(final ModuleFacts newModules) {
        return new ArchitectureModel(types, roles, relations, findings, scope, adapters, placements, partitioning,
            newModules, code, processes);
    }

    public boolean hasErrors() {
        return findings.stream().anyMatch(finding -> finding.severity() == Severity.ERROR);
    }
}
