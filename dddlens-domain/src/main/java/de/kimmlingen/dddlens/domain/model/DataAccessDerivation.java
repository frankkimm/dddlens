package de.kimmlingen.dddlens.domain.model;

import de.kimmlingen.dddlens.domain.adapter.MapperInfo;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Derives which aggregates a port reads or writes and from which aggregates a read model is projected, where the
 * configuration says nothing about it (convention {@code dataAccess}).
 *
 * <ul>
 * <li>A port reads from and writes to the aggregates of the persistence types its adapters use. A persistence type
 * belongs to the aggregate a mapper maps it to (its root or a part of it), else to the aggregate of the repository whose
 * adapter uses it, else to the aggregate whose name its name starts with. Methods named like a change
 * ({@code create…}, {@code update…}, {@code delete…} …) write, the others read.</li>
 * <li>A read model is projected from the aggregates its fields name: a field named like the identity field of an
 * aggregate ({@code oeId}, {@code oeIds}), a field whose type is part of an aggregate, and the sources of a read model
 * it holds.</li>
 * </ul>
 *
 * <p>A type with declared links keeps them; the derivation adds nothing to it.</p>
 */
public final class DataAccessDerivation {

    private static final List<String> WRITING = List.of("create", "update", "delete", "deactivate", "activate",
        "save", "persist", "insert", "remove", "replace", "write", "store", "upsert", "merge", "add", "set", "mark",
        "lock", "unlock", "release", "acquire", "put", "apply", "assign", "clear", "purge", "register");

    private static final List<String> ENTITY_SUFFIXES = List.of("JpaEntity", "Entity", "Jpa", "Document", "Record",
        "Row", "Table");

    private static final Set<Role> PORTS = Set.of(Role.OUTBOUND_SERVICE, Role.SECONDARY_PORT, Role.PORT);

    // the source the inheritance of roles gives a subtype, followed by the simple name of the supertype
    private static final String INHERITED = "inheritRoleToSubtypes via ";

    private static final Set<Role> MEMBERS = Set.of(Role.ENTITY, Role.VALUE_OBJECT, Role.IDENTITY, Role.DOMAIN_EVENT);

    /**
     * What the derivation found, by type.
     *
     * @param projectionOf aggregates a read model is projected from
     * @param readsFrom    aggregates a port reads
     * @param writesTo     aggregates a port writes
     */
    public record Derived(SortedMap<TypeRef, SortedSet<TypeRef>> projectionOf,
            SortedMap<TypeRef, SortedSet<TypeRef>> readsFrom, SortedMap<TypeRef, SortedSet<TypeRef>> writesTo) {

        /**
         * Makes the maps unmodifiable.
         *
         * @param projectionOf projection sources; {@code null} becomes empty
         * @param readsFrom    read aggregates; {@code null} becomes empty
         * @param writesTo     written aggregates; {@code null} becomes empty
         */
        public Derived {
            projectionOf = copy(projectionOf);
            readsFrom = copy(readsFrom);
            writesTo = copy(writesTo);
        }

        /**
         * Tells whether nothing was derived.
         *
         * @return {@code true} without any link
         */
        public boolean isEmpty() {
            return projectionOf.isEmpty() && readsFrom.isEmpty() && writesTo.isEmpty();
        }

        /**
         * Returns the types something was derived for, sorted.
         *
         * @return the types
         */
        public SortedSet<TypeRef> types() {
            final SortedSet<TypeRef> result = new TreeSet<>(projectionOf.keySet());
            result.addAll(readsFrom.keySet());
            result.addAll(writesTo.keySet());
            return result;
        }

        private static SortedMap<TypeRef, SortedSet<TypeRef>> copy(final Map<TypeRef, SortedSet<TypeRef>> links) {
            final SortedMap<TypeRef, SortedSet<TypeRef>> result = new TreeMap<>();
            if (links != null) {
                links.forEach((type, targets) -> result.put(type, Collections.unmodifiableSortedSet(
                    new TreeSet<>(targets))));
            }
            return Collections.unmodifiableSortedMap(result);
        }
    }

    /**
     * Derives the links of the types that declare none.
     *
     * @param model    the model with roles and adapters
     * @param declared links the configuration declares independently of the roles
     * @return the derived links
     */
    public Derived derive(final ArchitectureModel model, final ClassLinks declared) {
        return derive(model, declared, false);
    }

    /**
     * Derives the links; with {@code all} also for types that declare some, to tell which declarations the convention
     * covers.
     *
     * @param model    the model with roles and adapters
     * @param declared links the configuration declares independently of the roles
     * @param all      {@code true} to derive for every port and read model
     * @return the derived links
     */
    public Derived derive(final ArchitectureModel model, final ClassLinks declared, final boolean all) {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(declared, "declared");
        if (model.aggregates().isEmpty()) {
            return new Derived(null, null, null);
        }
        final Aggregates aggregates = new Aggregates(model);
        final SortedMap<TypeRef, SortedSet<TypeRef>> readsFrom = new TreeMap<>();
        final SortedMap<TypeRef, SortedSet<TypeRef>> writesTo = new TreeMap<>();
        ports(model, declared, all, aggregates, readsFrom, writesTo);
        final SortedMap<TypeRef, SortedSet<TypeRef>> projectionOf = new TreeMap<>();
        final Map<TypeRef, SortedSet<TypeRef>> memo = new HashMap<>();
        model.typesWithRole(Role.READ_MODEL).forEach(readModel -> {
            if (all || !declaresProjection(model, declared, readModel)) {
                final SortedSet<TypeRef> sources = projection(model, declared, all, aggregates, readModel, memo,
                    new HashSet<>());
                if (!sources.isEmpty()) {
                    projectionOf.put(readModel, sources);
                }
            }
        });
        inherited(model, declared, all, projectionOf, readsFrom, writesTo);
        return new Derived(projectionOf, readsFrom, writesTo);
    }

    /**
     * A subtype that inherits its role from a type with derived links ({@code inheritRoleToSubtypes via …}) inherits
     * the links of that type as well, as it would inherit declared ones; a subtype that declares its own keeps them.
     */
    private static void inherited(final ArchitectureModel model, final ClassLinks declared, final boolean all,
            final SortedMap<TypeRef, SortedSet<TypeRef>> projectionOf,
            final SortedMap<TypeRef, SortedSet<TypeRef>> readsFrom,
            final SortedMap<TypeRef, SortedSet<TypeRef>> writesTo) {
        final List<SortedMap<TypeRef, SortedSet<TypeRef>>> maps = List.of(projectionOf, readsFrom, writesTo);
        boolean grown = true;
        while (grown) {
            grown = false;
            for (final TypeInfo info : model.types().values()) {
                final TypeRef type = info.type();
                final Optional<ResolvedRole> role = model.rolesOf(type).dddRole();
                if (role.isEmpty() || maps.stream().anyMatch(map -> map.containsKey(type))
                    || !Objects.toString(role.get().effective().source().ref(), "").startsWith(INHERITED)
                    || !all && (declaresProjection(model, declared, type) || declaresAccess(model, declared, type))) {
                    continue;
                }
                final String via = role.get().effective().source().ref().substring(INHERITED.length());
                final Optional<TypeRef> from = supertypes(model, type).stream()
                    .filter(supertype -> supertype.simpleName().equals(via)).findFirst();
                if (from.isPresent() && maps.stream().anyMatch(map -> map.containsKey(from.get()))) {
                    maps.forEach(map -> {
                        if (map.containsKey(from.get())) {
                            map.put(type, map.get(from.get()));
                        }
                    });
                    grown = true;
                }
            }
        }
    }

    private static Set<TypeRef> supertypes(final ArchitectureModel model, final TypeRef type) {
        final Set<TypeRef> result = new java.util.LinkedHashSet<>();
        final Deque<TypeRef> open = new ArrayDeque<>(List.of(type));
        while (!open.isEmpty()) {
            final TypeInfo info = model.types().get(open.poll());
            if (info != null) {
                info.supertypes().stream().filter(result::add).forEach(open::add);
            }
        }
        return result;
    }

    /**
     * Gives the types without declared links the derived ones: in the details of their roles and as relations.
     *
     * @param model    the model with roles and adapters
     * @param declared links the configuration declares independently of the roles
     * @return the model with the derived links
     */
    public ArchitectureModel apply(final ArchitectureModel model, final ClassLinks declared) {
        final Derived derived = derive(model, declared);
        if (derived.isEmpty()) {
            return model;
        }
        final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>(model.roles());
        final SortedSet<Relation> relations = new TreeSet<>(model.relations());
        derived.projectionOf().forEach((type, sources) -> {
            roles.put(type, withLinks(roles.get(type), Set.of(Role.READ_MODEL), sources, null, null));
            sources.stream().filter(source -> !source.equals(type)).forEach(source -> relations.add(new Relation(type,
                source, RelationKind.PROJECTED_FROM, "", Cardinality.ONE)));
        });
        for (final TypeRef type : derived.types()) {
            final SortedSet<TypeRef> reads = derived.readsFrom().get(type);
            final SortedSet<TypeRef> writes = derived.writesTo().get(type);
            if (reads == null && writes == null) {
                continue;
            }
            roles.put(type, withLinks(roles.get(type), PORTS, null, reads, writes));
            link(relations, type, reads, RelationKind.READS_FROM);
            link(relations, type, writes, RelationKind.WRITES_TO);
        }
        return new ArchitectureModel(model.types(), roles, relations, model.findings(), model.scope(),
            model.adapters(), model.placements(), model.partitioning(), model.modules(), model.code(),
            model.processes());
    }

    private static void link(final SortedSet<Relation> relations, final TypeRef type, final Set<TypeRef> targets,
            final RelationKind kind) {
        if (targets != null) {
            targets.stream().filter(target -> !target.equals(type)).forEach(target -> relations.add(new Relation(
                type, target, kind, "", Cardinality.ONE)));
        }
    }

    private static ResolvedRoles withLinks(final ResolvedRoles roles, final Set<Role> on,
            final SortedSet<TypeRef> projectionOf, final SortedSet<TypeRef> readsFrom,
            final SortedSet<TypeRef> writesTo) {
        return new ResolvedRoles(withLinks(roles.ddd(), on, projectionOf, readsFrom, writesTo),
            withLinks(roles.hexagonal(), on, projectionOf, readsFrom, writesTo));
    }

    private static ResolvedRole withLinks(final ResolvedRole role, final Set<Role> on,
            final SortedSet<TypeRef> projectionOf, final SortedSet<TypeRef> readsFrom,
            final SortedSet<TypeRef> writesTo) {
        if (role == null || !on.contains(role.role())) {
            return role;
        }
        final RoleDetails details = role.details();
        return role.withDetails(new RoleDetails(details.identityField(), details.identityOf(), details.valueType(),
            details.aggregate(), details.readModel(), details.query(),
            projectionOf == null ? details.projectionOf() : projectionOf,
            readsFrom == null ? details.readsFrom() : readsFrom, writesTo == null ? details.writesTo() : writesTo,
            details.diagramGroup()));
    }

    private static void ports(final ArchitectureModel model, final ClassLinks declared, final boolean all,
            final Aggregates aggregates, final SortedMap<TypeRef, SortedSet<TypeRef>> readsFrom,
            final SortedMap<TypeRef, SortedSet<TypeRef>> writesTo) {
        final Map<TypeRef, TypeRef> ofEntity = entityAggregates(model, aggregates);
        final Map<TypeRef, SortedSet<TypeRef>> byPort = new TreeMap<>();
        for (final OutboundAdapterInfo adapter : model.adapters().outbound()) {
            final SortedSet<TypeRef> touched = new TreeSet<>();
            entities(adapter).stream().map(ofEntity::get).filter(Objects::nonNull).forEach(touched::add);
            adapter.ports().forEach(port -> byPort.computeIfAbsent(port, key -> new TreeSet<>()).addAll(touched));
        }
        byPort.forEach((port, touched) -> {
            final ResolvedRoles roles = model.rolesOf(port);
            final TypeInfo info = model.types().get(port);
            if (touched.isEmpty() || info == null || roles.has(Role.REPOSITORY)
                || PORTS.stream().noneMatch(roles::has) || !all && declaresAccess(model, declared, port)) {
                return;
            }
            boolean reads = false;
            boolean writes = false;
            for (final MethodInfo method : info.methods()) {
                if (writing(method.name())) {
                    writes = true;
                } else {
                    reads = true;
                }
            }
            if (reads) {
                readsFrom.put(port, touched);
            }
            if (writes) {
                writesTo.put(port, touched);
            }
        });
    }

    private static boolean writing(final String method) {
        return WRITING.stream().anyMatch(prefix -> method.equals(prefix) || method.startsWith(prefix)
            && method.length() > prefix.length() && Character.isUpperCase(method.charAt(prefix.length())));
    }

    /**
     * Tells which aggregates the persistence types of each outbound adapter belong to, as for the ports.
     *
     * @param model the model with roles and adapters
     * @return the aggregates by adapter, sorted; an adapter without persistence types of an aggregate has none
     */
    public SortedMap<TypeRef, SortedSet<TypeRef>> adapterAggregates(final ArchitectureModel model) {
        final SortedMap<TypeRef, SortedSet<TypeRef>> result = new TreeMap<>();
        if (model.aggregates().isEmpty()) {
            return result;
        }
        final Map<TypeRef, TypeRef> ofEntity = entityAggregates(model, new Aggregates(model));
        for (final OutboundAdapterInfo adapter : model.adapters().outbound()) {
            final SortedSet<TypeRef> touched = new TreeSet<>();
            entities(adapter).stream().map(ofEntity::get).filter(Objects::nonNull).forEach(touched::add);
            if (!touched.isEmpty()) {
                result.put(adapter.type(), touched);
            }
        }
        return result;
    }

    /**
     * Tells which aggregate the table of each persistence type belongs to, as for the ports.
     *
     * @param model the model with roles and adapters
     * @return the aggregate by table name; a table without a persistence type of an aggregate has none
     */
    public Map<String, TypeRef> tableAggregates(final ArchitectureModel model) {
        final Map<String, TypeRef> result = new TreeMap<>();
        if (model.aggregates().isEmpty()) {
            return result;
        }
        final Map<TypeRef, TypeRef> ofEntity = entityAggregates(model, new Aggregates(model));
        for (final PersistenceEntity entity : model.adapters().entities()) {
            final TypeRef aggregate = ofEntity.get(entity.type());
            if (aggregate != null && entity.table() != null) {
                result.putIfAbsent(entity.table(), aggregate);
            }
        }
        return result;
    }

    private static Set<TypeRef> entities(final OutboundAdapterInfo adapter) {
        final Set<TypeRef> result = new TreeSet<>(adapter.entities());
        adapter.collaborators().forEach(collaborator -> {
            if (collaborator instanceof OutboundAdapterInfo.RepositoryUse repository) {
                if (repository.managedEntity() != null) {
                    result.add(repository.managedEntity());
                }
                result.addAll(repository.usedEntities());
            }
        });
        return result;
    }

    /**
     * The aggregate of each persistence type: by a mapper to a part of the aggregate, else by the repository whose
     * adapter uses it, else by its name. A persistence type that maps to parts of several aggregates has none.
     */
    private static Map<TypeRef, TypeRef> entityAggregates(final ArchitectureModel model,
            final Aggregates aggregates) {
        final Set<TypeRef> entities = new TreeSet<>();
        model.adapters().entities().stream().map(PersistenceEntity::type).forEach(entities::add);
        model.adapters().outbound().forEach(adapter -> entities.addAll(entities(adapter)));
        final Map<TypeRef, Set<TypeRef>> mapped = new HashMap<>();
        for (final MapperInfo mapper : model.adapters().mappers()) {
            for (final MapperInfo.TypeMapping mapping : mapper.mappings()) {
                mapped(mapped, entities, aggregates, mapping.source(), mapping.target());
                mapped(mapped, entities, aggregates, mapping.target(), mapping.source());
            }
        }
        final Map<TypeRef, TypeRef> byRepository = new HashMap<>();
        for (final OutboundAdapterInfo adapter : model.adapters().outbound()) {
            adapter.ports().stream().filter(port -> model.rolesOf(port).has(Role.REPOSITORY))
                .map(port -> model.rolesOf(port).dddRole().map(role -> role.details().aggregate()).orElse(null))
                .filter(Objects::nonNull).findFirst()
                .ifPresent(aggregate -> entities(adapter).forEach(entity -> byRepository.putIfAbsent(entity,
                    aggregate)));
        }
        final Map<TypeRef, TypeRef> result = new HashMap<>();
        for (final TypeRef entity : entities) {
            final Set<TypeRef> byMapper = mapped.getOrDefault(entity, Set.of());
            if (byMapper.size() == 1) {
                result.put(entity, byMapper.iterator().next());
            } else if (byMapper.isEmpty() && byRepository.containsKey(entity)) {
                result.put(entity, byRepository.get(entity));
            } else if (byMapper.isEmpty()) {
                aggregates.byName(stem(entity.simpleName())).ifPresent(aggregate -> result.put(entity, aggregate));
            }
        }
        return result;
    }

    private static void mapped(final Map<TypeRef, Set<TypeRef>> mapped, final Set<TypeRef> entities,
            final Aggregates aggregates, final TypeRef entity, final TypeRef other) {
        if (entities.contains(entity)) {
            aggregates.partOf(other).ifPresent(aggregate -> mapped.computeIfAbsent(entity, key -> new TreeSet<>())
                .add(aggregate));
        }
    }

    private static String stem(final String name) {
        for (final String suffix : ENTITY_SUFFIXES) {
            if (name.endsWith(suffix) && name.length() > suffix.length()) {
                return name.substring(0, name.length() - suffix.length());
            }
        }
        return name;
    }

    private static SortedSet<TypeRef> projection(final ArchitectureModel model, final ClassLinks declared,
            final boolean all, final Aggregates aggregates, final TypeRef readModel,
            final Map<TypeRef, SortedSet<TypeRef>> memo, final Set<TypeRef> visiting) {
        if (memo.containsKey(readModel)) {
            return memo.get(readModel);
        }
        if (!visiting.add(readModel)) {
            return Collections.emptySortedSet();
        }
        final SortedSet<TypeRef> sources = new TreeSet<>();
        final TypeInfo info = model.types().get(readModel);
        if (info != null) {
            for (final FieldInfo field : info.fields()) {
                aggregates.byIdentityField(field.name()).ifPresent(sources::add);
                final TypeRef type = field.type();
                if (type == null || type.equals(readModel)) {
                    continue;
                }
                final Optional<TypeRef> part = aggregates.partOf(type);
                if (part.isPresent()) {
                    sources.add(part.get());
                } else if (model.rolesOf(type).has(Role.READ_MODEL)) {
                    sources.addAll(!all && declaresProjection(model, declared, type)
                        ? declaredProjection(model, declared, type)
                        : projection(model, declared, all, aggregates, type, memo, visiting));
                }
            }
        }
        visiting.remove(readModel);
        memo.put(readModel, sources);
        return sources;
    }

    private static boolean declaresProjection(final ArchitectureModel model, final ClassLinks declared,
            final TypeRef type) {
        return !declaredProjection(model, declared, type).isEmpty();
    }

    private static SortedSet<TypeRef> declaredProjection(final ArchitectureModel model, final ClassLinks declared,
            final TypeRef type) {
        final SortedSet<TypeRef> result = new TreeSet<>(ClassLinks.of(declared.projectionOf(), type));
        roles(model, type).forEach(role -> result.addAll(role.details().projectionOf()));
        return result;
    }

    private static boolean declaresAccess(final ArchitectureModel model, final ClassLinks declared,
            final TypeRef type) {
        return !ClassLinks.of(declared.readsFrom(), type).isEmpty() || !ClassLinks.of(declared.writesTo(), type)
            .isEmpty() || roles(model, type).anyMatch(role -> !role.details().readsFrom().isEmpty()
                || !role.details().writesTo().isEmpty());
    }

    private static java.util.stream.Stream<ResolvedRole> roles(final ArchitectureModel model, final TypeRef type) {
        final ResolvedRoles roles = model.rolesOf(type);
        return java.util.stream.Stream.of(roles.dddRole(), roles.hexagonalRole()).flatMap(Optional::stream);
    }

    /**
     * Returns the groups of the outbound adapters (convention {@code adapterGroups}): the declared ones in their order,
     * then a group per aggregate, named after it, for the adapters no declared group names; a derived group named like
     * a declared one adds to it.
     *
     * @param model    the model with roles, adapters and parts
     * @param declared the declared groups with their adapters, in order
     * @return all groups with their adapters
     */
    public Map<String, List<TypeRef>> adapterGroups(final ArchitectureModel model,
            final Map<String, List<TypeRef>> declared) {
        final Map<String, List<TypeRef>> result = new java.util.LinkedHashMap<>();
        declared.forEach((name, adapters) -> result.put(name, new java.util.ArrayList<>(adapters)));
        final Set<TypeRef> grouped = new HashSet<>();
        declared.values().forEach(grouped::addAll);
        final Map<TypeRef, List<TypeRef>> byAggregate = new java.util.LinkedHashMap<>();
        model.aggregates().forEach(aggregate -> byAggregate.put(aggregate, new java.util.ArrayList<>()));
        adapterAggregate(model, grouped).forEach((adapter, aggregate) -> byAggregate.get(aggregate).add(adapter));
        byAggregate.forEach((aggregate, adapters) -> {
            if (!adapters.isEmpty()) {
                result.computeIfAbsent(aggregate.simpleName(), name -> new java.util.ArrayList<>()).addAll(adapters);
            }
        });
        return result;
    }

    /**
     * Returns the aggregate of each outbound adapter not grouped yet: the aggregate of the persistence types it uses,
     * else of what its ports manage, read and write; of several, the one of the part its ports belong to, then the one
     * its name starts with.
     *
     * @param model   the model with roles, adapters and parts
     * @param grouped adapters the configuration groups already
     * @return the aggregate by adapter, in the order of the adapters; an adapter without a single one is missing
     */
    public Map<TypeRef, TypeRef> adapterAggregate(final ArchitectureModel model, final Set<TypeRef> grouped) {
        final Map<TypeRef, TypeRef> result = new java.util.LinkedHashMap<>();
        if (model.aggregates().isEmpty()) {
            return result;
        }
        final Map<TypeRef, SortedSet<TypeRef>> persisted = adapterAggregates(model);
        for (final OutboundAdapterInfo adapter : model.adapters().outbound()) {
            if (grouped.contains(adapter.type())) {
                continue;
            }
            SortedSet<TypeRef> candidates = persisted.get(adapter.type());
            if (candidates == null || candidates.isEmpty()) {
                candidates = portAggregates(model, adapter);
            }
            chosen(model, adapter, candidates).ifPresent(aggregate -> result.put(adapter.type(), aggregate));
        }
        return result;
    }

    private static SortedSet<TypeRef> portAggregates(final ArchitectureModel model, final OutboundAdapterInfo adapter) {
        final SortedSet<TypeRef> result = new TreeSet<>();
        for (final TypeRef port : adapter.ports()) {
            roles(model, port).filter(role -> role.role() == Role.REPOSITORY || PORTS.contains(role.role()))
                .map(ResolvedRole::details).forEach(details -> {
                    if (details.aggregate() != null) {
                        result.add(details.aggregate());
                    }
                    result.addAll(details.readsFrom());
                    result.addAll(details.writesTo());
                });
        }
        result.retainAll(new HashSet<>(model.aggregates()));
        return result;
    }

    private static Optional<TypeRef> chosen(final ArchitectureModel model, final OutboundAdapterInfo adapter,
            final SortedSet<TypeRef> candidates) {
        if (candidates.size() <= 1) {
            return candidates.stream().findFirst();
        }
        // the aggregate of the part the ports belong to
        final var parts = model.partitioning().assignments().byType();
        final Set<String> portParts = new TreeSet<>();
        adapter.ports().stream().map(parts::get).filter(Objects::nonNull)
            .forEach(assignment -> portParts.add(assignment.partition()));
        final List<TypeRef> inPart = candidates.stream().filter(aggregate -> parts.containsKey(aggregate)
            && portParts.contains(parts.get(aggregate).partition())).toList();
        if (inPart.size() == 1) {
            return Optional.of(inPart.getFirst());
        }
        // the aggregate the name of the adapter starts with, the longest
        final String name = adapter.type().simpleName().toLowerCase(Locale.ROOT);
        final List<TypeRef> named = candidates.stream().filter(aggregate -> name.startsWith(
            aggregate.simpleName().toLowerCase(Locale.ROOT))).toList();
        final int longest = named.stream().mapToInt(aggregate -> aggregate.simpleName().length()).max().orElse(0);
        final List<TypeRef> best = named.stream().filter(aggregate -> aggregate.simpleName().length() == longest)
            .toList();
        return best.size() == 1 ? Optional.of(best.getFirst()) : Optional.empty();
    }

    /**
     * The aggregates of the model with what belongs to them: the root, the types of its frame (entities, values and
     * identities reached through fields, and their subtypes) and the names of the identity fields.
     */
    private static final class Aggregates {

        private final List<TypeRef> roots;
        private final Map<TypeRef, Set<TypeRef>> members = new HashMap<>();
        private final Map<String, Set<TypeRef>> identityFields = new HashMap<>();
        private final Set<TypeRef> rootIdentities = new HashSet<>();

        Aggregates(final ArchitectureModel model) {
            roots = model.aggregates();
            for (final TypeRef root : roots) {
                final RoleDetails details = model.rolesOf(root).dddRole().map(ResolvedRole::details)
                    .orElse(RoleDetails.none());
                final TypeRef owner = details.identityOf() != null && roots.contains(details.identityOf())
                    ? details.identityOf() : root;
                final TypeInfo info = model.types().get(root);
                if (details.identityField() != null && info != null) {
                    identityFields.computeIfAbsent(details.identityField(), key -> new HashSet<>()).add(owner);
                    final FieldInfo field = info.field(details.identityField());
                    if (field != null && field.type() != null) {
                        rootIdentities.add(field.type());
                    }
                }
            }
            for (final TypeRef root : roots) {
                frame(model, root).forEach(type -> members.computeIfAbsent(type, key -> new HashSet<>()).add(root));
            }
        }

        private Set<TypeRef> frame(final ArchitectureModel model, final TypeRef root) {
            final Set<TypeRef> frame = new HashSet<>();
            final Deque<TypeRef> open = new ArrayDeque<>(List.of(root));
            while (!open.isEmpty()) {
                final TypeInfo info = model.types().get(open.pop());
                if (info == null) {
                    continue;
                }
                for (final FieldInfo field : info.fields()) {
                    final TypeRef type = field.type();
                    if (type != null && member(model, type) && frame.add(type)) {
                        open.push(type);
                    }
                }
            }
            // subtypes of a part are parts as well, e.g. the kinds of an address
            boolean grown = true;
            while (grown) {
                grown = false;
                for (final TypeInfo info : model.types().values()) {
                    if (!frame.contains(info.type()) && member(model, info.type())
                        && info.supertypes().stream().anyMatch(frame::contains)) {
                        frame.add(info.type());
                        grown = true;
                    }
                }
            }
            return frame;
        }

        private boolean member(final ArchitectureModel model, final TypeRef type) {
            final ResolvedRoles roles = model.rolesOf(type);
            return !roots.contains(type) && !rootIdentities.contains(type) && MEMBERS.stream().anyMatch(roles::has);
        }

        /** The aggregate a type is the root or a part of; empty for a part of several. */
        Optional<TypeRef> partOf(final TypeRef type) {
            if (roots.contains(type)) {
                return Optional.of(type);
            }
            final Set<TypeRef> owners = members.getOrDefault(type, Set.of());
            return owners.size() == 1 ? Optional.of(owners.iterator().next()) : Optional.empty();
        }

        /** The aggregate whose identity field has the name, also in the plural ({@code oeIds}). */
        Optional<TypeRef> byIdentityField(final String name) {
            Set<TypeRef> owners = identityFields.get(name);
            if (owners == null && name.length() > 1 && name.endsWith("s")) {
                owners = identityFields.get(name.substring(0, name.length() - 1));
            }
            return owners != null && owners.size() == 1 ? Optional.of(owners.iterator().next()) : Optional.empty();
        }

        /** The aggregate with the longest name the given name starts with. */
        Optional<TypeRef> byName(final String name) {
            final String lower = name.toLowerCase(Locale.ROOT);
            return roots.stream().filter(root -> lower.startsWith(root.simpleName().toLowerCase(Locale.ROOT)))
                .max((left, right) -> Integer.compare(left.simpleName().length(), right.simpleName().length()));
        }
    }
}
