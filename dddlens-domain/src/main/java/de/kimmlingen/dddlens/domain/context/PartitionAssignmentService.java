package de.kimmlingen.dddlens.domain.context;

import de.kimmlingen.dddlens.domain.context.PartitionAssignment.Basis;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.PackagePattern;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypePlacement;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Assigns every considered type of an application to one of its declared parts. Precedence: a class named under
 * {@code classes}, then the frame and the use cases of a named aggregate, then a named Maven module the type stems
 * from, then the most specific matching package pattern. A type that would belong to several parts on its highest level belongs to a common part among its
 * candidates if there is one; otherwise it stays without part and is reported, as is a type without any candidate.
 *
 * <p>Considered are types in scope with a role of the domain model or a port; adapters and enums need no part. An application without declaration is one implicit part, and no type is reported.</p>
 */
public final class PartitionAssignmentService {

    private static final Set<Role> NOT_CONSIDERED = Set.of(Role.PRIMARY_ADAPTER, Role.SECONDARY_ADAPTER);

    private static final Set<Role> USE_CASES = Set.of(Role.APPLICATION_SERVICE, Role.QUERY_HANDLER,
        Role.PRIMARY_PORT);

    private static final Set<Basis> SUBJECT = Set.of(Basis.RETURN, Basis.NAME);

    /**
     * Result of the assignment.
     *
     * @param assignments the parts and the part of each type
     * @param findings    types without or with several parts, parts without types
     * @param errors      contradictions of the declaration with the model, each naming its position
     */
    public record Result(PartitionAssignments assignments, List<Finding> findings, List<String> errors) {

        /**
         * Copies the lists.
         *
         * @param assignments the assignments
         * @param findings    findings; {@code null} becomes empty
         * @param errors      errors; {@code null} becomes empty
         */
        public Result {
            Objects.requireNonNull(assignments, "assignments");
            findings = findings == null ? List.of() : List.copyOf(findings);
            errors = errors == null ? List.of() : List.copyOf(errors);
        }
    }

    /**
     * Assigns the types.
     *
     * @param model        the model with types, roles and scope
     * @param name         name of the application for the implicit part
     * @param kind         what the parts are
     * @param declarations declared parts; empty for an application as one part
     * @return assignments, findings and errors
     */
    public Result assign(final ArchitectureModel model, final String name, final PartitionKind kind,
            final List<PartitionDeclaration> declarations) {
        return assign(model, name, kind, declarations, false);
    }

    /**
     * Assigns the types; a type without part may take the part of the types it uses (convention
     * {@code partitionDerivation}).
     *
     * @param model        the model with types, roles and scope
     * @param name         name of the application for the implicit part
     * @param kind         what the parts are
     * @param declarations declared parts; empty for an application as one part
     * @param derive       {@code true} to derive the part of a type without one from the types it uses
     * @return assignments, findings and errors
     */
    public Result assign(final ArchitectureModel model, final String name, final PartitionKind kind,
            final List<PartitionDeclaration> declarations, final boolean derive) {
        if (declarations.isEmpty()) {
            return new Result(PartitionAssignments.implicit(name), null, null);
        }
        final List<String> errors = validate(model, declarations);
        final List<Partition> partitions = partitions(declarations);
        if (!errors.isEmpty()) {
            return new Result(new PartitionAssignments(kind, partitions, null, true), null, errors);
        }
        final Set<TypeRef> considered = considered(model);
        final TypeUsages usages = TypeUsages.of(model);
        final Map<TypeRef, EnumMap<Basis, Set<String>>> candidates = new TreeMap<>();
        final Set<TypeRef> declaredRoots = new TreeSet<>();
        declarations.forEach(declaration -> declaredRoots.addAll(declaration.aggregates()));
        for (final PartitionDeclaration declaration : declarations) {
            declaration.classes().forEach(type -> candidate(candidates, type, Basis.CLASS, declaration.name()));
            declaration.classes().stream().filter(considered::contains).filter(type -> USE_CASES.stream()
                .anyMatch(model.rolesOf(type)::has)).forEach(useCase -> related(model, usages, considered, useCase)
                    .forEach(type -> candidate(candidates, type, Basis.CLASS, declaration.name())));
            aggregateMembers(model, usages, considered, declaration, declaredRoots).forEach(type -> candidate(
                candidates, type, Basis.AGGREGATE, declaration.name()));
        }
        moduleCandidates(model, considered, declarations, candidates);
        packageCandidates(considered, declarations, candidates);
        final Set<String> common = new HashSet<>();
        declarations.stream().filter(PartitionDeclaration::common).forEach(declaration -> common.add(
            declaration.name()));
        domainServices(model, usages, considered, candidates, common);
        final SortedMap<TypeRef, PartitionAssignment> byType = new TreeMap<>();
        final List<Finding> findings = new ArrayList<>();
        final List<TypeRef> missing = new ArrayList<>();
        final SortedMap<TypeRef, Set<String>> ambiguous = new TreeMap<>();
        for (final TypeRef type : considered) {
            final EnumMap<Basis, Set<String>> found = candidates.get(type);
            if (found == null || found.isEmpty()) {
                missing.add(type);
                continue;
            }
            final Basis basis = found.keySet().iterator().next();
            final Set<String> top = found.get(basis);
            if (top.size() == 1) {
                final String partition = top.iterator().next();
                byType.put(type, new PartitionAssignment(type, partition, basis, via(model, declarations,
                    partition, basis, type)));
                continue;
            }
            final Set<String> allCommon = new TreeSet<>();
            found.values().forEach(names -> names.stream().filter(common::contains).forEach(allCommon::add));
            if (allCommon.size() == 1) {
                final String partition = allCommon.iterator().next();
                final Basis commonBasis = found.entrySet().stream().filter(entry -> entry.getValue()
                    .contains(partition)).map(Map.Entry::getKey).findFirst().orElse(basis);
                byType.put(type, new PartitionAssignment(type, partition, commonBasis, via(model, declarations,
                    partition, commonBasis, type)));
            } else {
                ambiguous.put(type, new TreeSet<>(top));
            }
        }
        if (derive) {
            final Set<String> allParts = new TreeSet<>();
            declarations.forEach(declaration -> allParts.add(declaration.name()));
            boolean progress = true;
            while (progress) {
                derived(usages, missing, common, byType);
                // ambiguous on their highest level, or using types of several parts
                final Map<TypeRef, Set<String>> open = new TreeMap<>(ambiguous);
                missing.stream().filter(type -> !byType.containsKey(type)).forEach(type -> {
                    final Set<String> parts = usedParts(usages, type, byType);
                    // a type using no type of any part may be settled by what it returns or by its name
                    open.put(type, parts.isEmpty() ? allParts : parts);
                });
                progress = MainSubject.decide(model, declarations, common, open, byType);
                // a use case settled by its subject takes its inputs and implementations along
                for (final PartitionAssignment assignment : List.copyOf(byType.values())) {
                    if (SUBJECT.contains(assignment.basis()) && USE_CASES.stream().anyMatch(model.rolesOf(
                        assignment.type())::has)) {
                        for (final TypeRef type : related(model, usages, considered, assignment.type())) {
                            // only what nothing settled or the uses alone settled; each type changes once at most
                            final PartitionAssignment own = byType.get(type);
                            if (own == null || own.basis() == Basis.DERIVED
                                && !own.partition().equals(assignment.partition())) {
                                byType.put(type, new PartitionAssignment(type, assignment.partition(),
                                    assignment.basis(), assignment.via()));
                                progress = true;
                            }
                        }
                    }
                }
            }
        }
        ambiguous.forEach((type, top) -> {
            if (!byType.containsKey(type)) {
                findings.add(Finding.of(FindingCategory.PARTITION_AMBIGUOUS, type, type.qualifiedName(),
                    String.join(", ", top)));
            }
        });
        for (final TypeRef type : missing) {
            if (!byType.containsKey(type)) {
                final Set<String> parts = usedParts(usages, type, byType);
                findings.add(parts.size() > 1 && derive
                    ? Finding.of(FindingCategory.PARTITION_AMBIGUOUS, type, type.qualifiedName(),
                        String.join(", ", parts))
                    : Finding.of(FindingCategory.PARTITION_MISSING, type, type.qualifiedName()));
            }
        }
        final Set<String> used = new HashSet<>();
        byType.values().forEach(assignment -> used.add(assignment.partition()));
        partitions.stream().filter(partition -> !used.contains(partition.name())).forEach(partition -> findings.add(
            Finding.of(FindingCategory.PARTITION_EMPTY, null, partition.name())));
        return new Result(new PartitionAssignments(kind, partitions, byType, true), findings, null);
    }

    /**
     * Gives the types without part the part of the types they use, as long as that settles a type: one part, or one
     * common part among several. Types assigned this way count for the next ones, so that chains are followed.
     */
    private static void derived(final TypeUsages usages, final List<TypeRef> missing, final Set<String> common,
            final SortedMap<TypeRef, PartitionAssignment> byType) {
        boolean progress = true;
        while (progress) {
            progress = false;
            for (final TypeRef type : missing) {
                if (byType.containsKey(type)) {
                    continue;
                }
                final Set<String> parts = usedParts(usages, type, byType);
                final Set<String> commonOnes = new TreeSet<>(parts);
                commonOnes.retainAll(common);
                final String partition = parts.size() == 1 ? parts.iterator().next()
                    : parts.size() > 1 && commonOnes.size() == 1 ? commonOnes.iterator().next() : null;
                if (partition != null) {
                    byType.put(type, new PartitionAssignment(type, partition, Basis.DERIVED, usages.usedBy(type)
                        .keySet().stream().filter(used -> byType.containsKey(used)
                            && byType.get(used).partition().equals(partition)).findFirst()
                        .map(TypeRef::simpleName).orElse(null)));
                    progress = true;
                }
            }
        }
    }

    private static Set<String> usedParts(final TypeUsages usages, final TypeRef type,
            final SortedMap<TypeRef, PartitionAssignment> byType) {
        final Set<String> parts = new TreeSet<>();
        usages.usedBy(type).keySet().stream().filter(used -> !used.equals(type)).map(byType::get)
            .filter(Objects::nonNull).forEach(assignment -> parts.add(assignment.partition()));
        return parts;
    }

    /**
     * Types that need a part: in scope, not an enum, with a role of the domain model or a port.
     *
     * @param model the model
     * @return the types, sorted
     */
    public static Set<TypeRef> considered(final ArchitectureModel model) {
        final Set<TypeRef> result = new TreeSet<>();
        model.roles().forEach((type, roles) -> {
            final TypeInfo info = model.types().get(type);
            if (info == null || info.kind() == TypeKind.ENUM || !model.scope().requiresRole(type)) {
                return;
            }
            final boolean domainOrPort = roles.dddRole().map(role -> !NOT_CONSIDERED.contains(role.role()))
                .orElse(false) || roles.hexagonalRole().map(role -> !NOT_CONSIDERED.contains(role.role()))
                    .orElse(false);
            if (domainOrPort) {
                result.add(type);
            }
        });
        return result;
    }

    private static List<String> validate(final ArchitectureModel model,
            final List<PartitionDeclaration> declarations) {
        final List<String> errors = new ArrayList<>();
        final Map<TypeRef, String> aggregateOwner = new HashMap<>();
        final Set<String> names = new HashSet<>();
        final boolean hasAggregates = !model.aggregates().isEmpty();
        for (final PartitionDeclaration declaration : declarations) {
            final String at = "partitions " + declaration.name() + (declaration.location().isEmpty() ? ""
                : " at " + declaration.location()) + ": ";
            if (!names.add(declaration.name())) {
                errors.add(at + "the name is used more than once");
            }
            if (!declaration.aggregates().isEmpty() && !hasAggregates) {
                errors.add(at + "the application has no aggregates; assign with packages or classes");
                continue;
            }
            for (final TypeRef aggregate : declaration.aggregates()) {
                if (!model.types().containsKey(aggregate)) {
                    errors.add(at + "unknown type " + aggregate.qualifiedName());
                } else if (!model.rolesOf(aggregate).has(Role.AGGREGATE_ROOT)) {
                    errors.add(at + aggregate.qualifiedName() + " is no AGGREGATE_ROOT");
                } else {
                    final String other = aggregateOwner.putIfAbsent(aggregate, declaration.name());
                    if (other != null) {
                        errors.add(at + aggregate.qualifiedName() + " is already assigned to " + other);
                    }
                }
            }
            declaration.classes().stream().filter(type -> !model.types().containsKey(type))
                .forEach(type -> errors.add(at + "unknown type " + type.qualifiedName()));
        }
        return errors;
    }

    /**
     * Creates the parts with unique abbreviations: the declared one, otherwise the first three letters of a single
     * word or the initials of several words.
     */
    private static List<Partition> partitions(final List<PartitionDeclaration> declarations) {
        final List<Partition> result = new ArrayList<>();
        final Set<String> taken = new HashSet<>();
        declarations.stream().map(PartitionDeclaration::abbreviation).filter(Objects::nonNull).forEach(taken::add);
        for (final PartitionDeclaration declaration : declarations) {
            String abbreviation = declaration.abbreviation();
            if (abbreviation == null) {
                final String base = abbreviation(declaration.name());
                abbreviation = base;
                for (int index = 2; taken.contains(abbreviation); index++) {
                    abbreviation = base + index;
                }
                taken.add(abbreviation);
            }
            result.add(new Partition(declaration.name(), declaration.description(), declaration.common(),
                declaration.classification(), abbreviation, false));
        }
        return result;
    }

    private static String abbreviation(final String name) {
        final String[] words = name.split("[^\\p{L}\\p{N}]+");
        final List<String> parts = new ArrayList<>();
        for (final String word : words) {
            if (!word.isEmpty()) {
                parts.add(word);
            }
        }
        if (parts.isEmpty()) {
            return "p";
        }
        if (parts.size() == 1) {
            final String word = parts.getFirst();
            return word.substring(0, Math.min(3, word.length())).toLowerCase(Locale.ROOT);
        }
        final StringBuilder initials = new StringBuilder();
        parts.stream().limit(4).forEach(word -> initials.append(word.charAt(0)));
        return initials.toString().toLowerCase(Locale.ROOT);
    }

    private static void candidate(final Map<TypeRef, EnumMap<Basis, Set<String>>> candidates, final TypeRef type,
            final Basis basis, final String partition) {
        candidates.computeIfAbsent(type, key -> new EnumMap<>(Basis.class))
            .computeIfAbsent(basis, key -> new TreeSet<>()).add(partition);
    }

    /**
     * Types belonging to the named aggregates of a declaration: the roots and everything in their frame, their
     * repositories and read models, the use cases and application services using a repository directly together
     * with their inputs and the types they implement or that implement them. A port that refers to several declared
     * aggregates belongs to all their parts, but is no evidence for the use cases using it.
     */
    private static Set<TypeRef> aggregateMembers(final ArchitectureModel model, final TypeUsages usages,
            final Set<TypeRef> considered, final PartitionDeclaration declaration, final Set<TypeRef> declaredRoots) {
        final Set<TypeRef> members = new TreeSet<>();
        for (final TypeRef root : declaration.aggregates()) {
            members.addAll(frame(model, usages, considered, root, identities(model)));
            final Set<TypeRef> repositories = new TreeSet<>();
            for (final TypeRef type : considered) {
                final ResolvedRoles roles = model.rolesOf(type);
                if (roles.has(Role.REPOSITORY) && root.equals(detail(roles, Role.REPOSITORY).aggregate())
                    || refersTo(roles, root, Role.SECONDARY_PORT, Role.PORT, Role.OUTBOUND_SERVICE)) {
                    repositories.add(type);
                }
                if (roles.has(Role.READ_MODEL) && contains(detail(roles, Role.READ_MODEL).projectionOf(), root)) {
                    members.add(type);
                }
            }
            members.addAll(repositories);
            final Set<TypeRef> evidence = new TreeSet<>();
            repositories.stream().filter(port -> referencedRoots(model, port, declaredRoots).size() <= 1)
                .forEach(evidence::add);
            for (final TypeRef type : considered) {
                if (USE_CASES.stream().anyMatch(model.rolesOf(type)::has) && usesDirectly(usages, type,
                    evidence)) {
                    members.add(type);
                    members.addAll(related(model, usages, considered, type));
                }
            }
        }
        return members;
    }

    private static Set<TypeRef> frame(final ArchitectureModel model, final TypeUsages usages,
            final Set<TypeRef> considered, final TypeRef root, final Map<TypeRef, TypeRef> identities) {
        final Set<TypeRef> frame = new TreeSet<>(Set.of(root));
        final Deque<TypeRef> open = new ArrayDeque<>(List.of(root));
        while (!open.isEmpty()) {
            final TypeRef current = open.pop();
            usages.usedBy(current).forEach((used, kind) -> {
                final ResolvedRoles roles = model.rolesOf(used);
                final TypeRef owner = identities.get(used);
                final boolean member = considered.contains(used) && !roles.has(Role.AGGREGATE_ROOT)
                    && (owner == null || owner.equals(root) || !model.rolesOf(owner).has(Role.AGGREGATE_ROOT))
                    && (kind == UsageEvidence.Kind.FIELD || roles.has(Role.DOMAIN_EVENT)
                        && current.equals(root))
                    && (roles.has(Role.ENTITY) || roles.has(Role.VALUE_OBJECT) || roles.has(Role.IDENTITY)
                        || roles.has(Role.DOMAIN_EVENT));
                if (member && frame.add(used)) {
                    open.push(used);
                }
            });
            for (final TypeRef subtype : usages.usersOf(current)) {
                final TypeInfo info = model.types().get(subtype);
                final ResolvedRoles roles = model.rolesOf(subtype);
                if (considered.contains(subtype) && info.supertypes().contains(current)
                    && !roles.has(Role.AGGREGATE_ROOT) && (roles.has(Role.ENTITY) || roles.has(Role.VALUE_OBJECT)
                        || roles.has(Role.DOMAIN_EVENT)) && frame.add(subtype)) {
                    open.push(subtype);
                }
            }
        }
        return frame;
    }

    /**
     * Owner of every identity type: the aggregate root or entity whose identity field has that type. A frame ends at
     * the identity of another aggregate root. A type that shares the identity of another ({@code identityOf}) is not
     * its owner; the shared aggregate is.
     */
    private static Map<TypeRef, TypeRef> identities(final ArchitectureModel model) {
        final Map<TypeRef, TypeRef> owners = new HashMap<>();
        final Map<TypeRef, TypeRef> shared = new HashMap<>();
        model.roles().forEach((type, roles) -> roles.dddRole().ifPresent(role -> {
            final String field = role.details().identityField();
            final TypeInfo info = model.types().get(type);
            if (field != null && info != null && info.field(field) != null) {
                final TypeRef identity = info.field(field).type();
                if (role.details().identityOf() == null) {
                    owners.putIfAbsent(identity, type);
                } else {
                    shared.putIfAbsent(identity, role.details().identityOf());
                }
            }
        }));
        shared.forEach(owners::putIfAbsent);
        return owners;
    }

    private static boolean usesDirectly(final TypeUsages usages, final TypeRef type, final Set<TypeRef> targets) {
        return usages.usedBy(type).entrySet().stream().anyMatch(entry -> targets.contains(entry.getKey())
            && (entry.getValue() == UsageEvidence.Kind.FIELD || entry.getValue() == UsageEvidence.Kind.CALL));
    }

    /**
     * Inputs of a use case and the use cases it implements or that implement it.
     */
    private static Set<TypeRef> related(final ArchitectureModel model, final TypeUsages usages,
            final Set<TypeRef> considered, final TypeRef useCase) {
        final Set<TypeRef> result = new TreeSet<>();
        usages.usedBy(useCase).forEach((used, kind) -> {
            final ResolvedRoles roles = model.rolesOf(used);
            if (!considered.contains(used)) {
                return;
            }
            if (kind == UsageEvidence.Kind.SIGNATURE && roles.has(Role.DOMAIN_COMMAND)
                || kind == UsageEvidence.Kind.SUPERTYPE && USE_CASES.stream().anyMatch(roles::has)) {
                result.add(used);
            }
        });
        for (final TypeRef user : usages.usersOf(useCase)) {
            final TypeInfo info = model.types().get(user);
            if (considered.contains(user) && info.supertypes().contains(useCase)) {
                result.add(user);
            }
        }
        return result;
    }

    /**
     * Candidates from the modules: a type stemming from a module a part names belongs to that part.
     */
    private static void moduleCandidates(final ArchitectureModel model, final Set<TypeRef> considered,
            final List<PartitionDeclaration> declarations,
            final Map<TypeRef, EnumMap<Basis, Set<String>>> candidates) {
        if (declarations.stream().allMatch(declaration -> declaration.modules().isEmpty())) {
            return;
        }
        for (final TypeRef type : considered) {
            final String module = module(model, type);
            if (module != null) {
                declarations.stream().filter(declaration -> declaration.modules().contains(module))
                    .forEach(declaration -> candidate(candidates, type, Basis.MODULE, declaration.name()));
            }
        }
    }

    private static String module(final ArchitectureModel model, final TypeRef type) {
        final TypePlacement placement = model.placements().get(type);
        return placement == null || placement.module() == null ? null : placement.module().name();
    }

    private static void packageCandidates(final Set<TypeRef> considered,
            final List<PartitionDeclaration> declarations,
            final Map<TypeRef, EnumMap<Basis, Set<String>>> candidates) {
        for (final TypeRef type : considered) {
            int best = -1;
            final Set<String> winners = new TreeSet<>();
            for (final PartitionDeclaration declaration : declarations) {
                for (final PackagePattern pattern : declaration.packages()) {
                    if (pattern.matches(type.packageName())) {
                        final int specificity = specificity(pattern);
                        if (specificity > best) {
                            best = specificity;
                            winners.clear();
                        }
                        if (specificity == best) {
                            winners.add(declaration.name());
                        }
                    }
                }
            }
            winners.forEach(partition -> candidate(candidates, type, Basis.PACKAGE, partition));
        }
    }

    private static int specificity(final PackagePattern pattern) {
        return pattern.expression().replace("..", "").length();
    }

    /**
     * Domain services belong to the part of the types they use, if these are all in one part. Types that are
     * candidates of several parts on their highest level are no evidence, and the common part counts only if no other
     * part is used. A matching package does not prevent this, since packages rank below aggregates.
     */
    private static void domainServices(final ArchitectureModel model, final TypeUsages usages,
            final Set<TypeRef> considered, final Map<TypeRef, EnumMap<Basis, Set<String>>> candidates,
            final Set<String> common) {
        for (final TypeRef type : considered) {
            final EnumMap<Basis, Set<String>> own = candidates.get(type);
            if (!model.rolesOf(type).has(Role.DOMAIN_SERVICE) || own != null
                && (own.containsKey(Basis.CLASS) || own.containsKey(Basis.AGGREGATE))) {
                continue;
            }
            final Set<String> parts = new TreeSet<>();
            for (final TypeRef used : usages.usedBy(type).keySet()) {
                final EnumMap<Basis, Set<String>> found = candidates.get(used);
                if (!used.equals(type) && found != null && !found.isEmpty()
                    && found.values().iterator().next().size() == 1) {
                    parts.addAll(found.values().iterator().next());
                }
            }
            if (parts.stream().anyMatch(part -> !common.contains(part))) {
                parts.removeAll(common);
            }
            if (parts.size() == 1) {
                candidate(candidates, type, Basis.AGGREGATE, parts.iterator().next());
            }
        }
    }

    private static String via(final ArchitectureModel model, final List<PartitionDeclaration> declarations,
            final String partition, final Basis basis, final TypeRef type) {
        final PartitionDeclaration declaration = declarations.stream().filter(candidate -> candidate.name()
            .equals(partition)).findFirst().orElseThrow();
        return switch (basis) {
            case CLASS, IMPLICIT, DERIVED, RETURN, NAME -> null;
            case AGGREGATE -> declaration.aggregates().stream().map(TypeRef::qualifiedName).sorted().findFirst()
                .orElse(null);
            case MODULE -> module(model, type);
            case PACKAGE -> declaration.packages().stream().filter(pattern -> pattern.matches(type.packageName()))
                .map(PackagePattern::expression).findFirst().orElse(null);
        };
    }

    private static RoleDetails detail(final ResolvedRoles roles, final Role role) {
        final List<ResolvedRole> candidates = new ArrayList<>();
        roles.dddRole().ifPresent(candidates::add);
        roles.hexagonalRole().ifPresent(candidates::add);
        return candidates.stream().filter(candidate -> candidate.role() == role).map(ResolvedRole::details)
            .findFirst().orElse(RoleDetails.none());
    }

    private static boolean refersTo(final ResolvedRoles roles, final TypeRef aggregate, final Role... ports) {
        for (final Role port : ports) {
            if (roles.has(port)) {
                final RoleDetails details = detail(roles, port);
                if (contains(details.readsFrom(), aggregate) || contains(details.writesTo(), aggregate)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Declared aggregate roots a repository or port refers to: the managed aggregate and the aggregates it reads
     * from or writes to.
     */
    private static Set<TypeRef> referencedRoots(final ArchitectureModel model, final TypeRef port,
            final Set<TypeRef> declaredRoots) {
        final ResolvedRoles roles = model.rolesOf(port);
        final Set<TypeRef> result = new TreeSet<>();
        if (roles.has(Role.REPOSITORY) && detail(roles, Role.REPOSITORY).aggregate() != null) {
            result.add(detail(roles, Role.REPOSITORY).aggregate());
        }
        for (final Role role : List.of(Role.SECONDARY_PORT, Role.PORT, Role.OUTBOUND_SERVICE)) {
            if (roles.has(role)) {
                final RoleDetails details = detail(roles, role);
                if (details.readsFrom() != null) {
                    result.addAll(details.readsFrom());
                }
                if (details.writesTo() != null) {
                    result.addAll(details.writesTo());
                }
            }
        }
        result.retainAll(declaredRoots);
        return result;
    }

    private static boolean contains(final Set<TypeRef> types, final TypeRef type) {
        return types != null && types.contains(type);
    }
}
