package de.kimmlingen.dddlens.application.rolemodel.service;

import de.kimmlingen.dddlens.application.parts.model.PartitionsConfig;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.model.TypeInventory;
import de.kimmlingen.dddlens.domain.context.PartitionAssignment;
import de.kimmlingen.dddlens.domain.convention.Convention;
import de.kimmlingen.dddlens.domain.convention.ConventionEffect;
import de.kimmlingen.dddlens.domain.convention.ConventionEntry;
import de.kimmlingen.dddlens.domain.convention.ConventionReport;
import de.kimmlingen.dddlens.domain.convention.RedundantEntry;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.ClassLinks;
import de.kimmlingen.dddlens.domain.model.DataAccessDerivation;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Tells what the conventions did in a run: how many types or entries each decided, which are switched off, and which
 * entries of the file a convention covers already, so that they can be left out.
 */
public final class ConventionReportService {

    private static final String PROFILE_RULES = Convention.PROFILE_RULES.id() + ":";

    // each round drops the entries whose removal changed a role; few rounds suffice, entries rarely depend on each other
    private static final int MAX_ROUNDS = 5;

    private static final DataAccessDerivation DATA_ACCESS = new DataAccessDerivation();


    private static final SortedSet<TypeRef> EMPTY = Collections.emptySortedSet();

    private static final Set<PartitionAssignment.Basis> DERIVED = Set.of(PartitionAssignment.Basis.DERIVED,
        PartitionAssignment.Basis.RETURN, PartitionAssignment.Basis.NAME);

    private final ProfileConventionService profiles;

    /**
     * Creates the service.
     *
     * @param profiles the convention of the profile rules, to tell which entries it covers
     */
    public ConventionReportService(final ProfileConventionService profiles) {
        this.profiles = profiles;
    }

    /**
     * Reports the conventions of a run.
     *
     * @param fromFile  the configuration of the file
     * @param effective the configuration of the run with the additions of the conventions
     * @param model     the model built with it
     * @param inventory the types of the application
     * @param rebuild   builds the roles of the model again for a configuration of the file, to check that the
     *                  entries named as covered can be left out together; {@code null} skips the check
     * @return the report
     */
    public ConventionReport report(final DddlensConfiguration fromFile, final ConventionService.Effective effective,
            final ArchitectureModel model, final TypeInventory inventory,
            final Function<DddlensConfiguration, ArchitectureModel> rebuild) {
        final List<ConventionEffect> effects = new ArrayList<>();
        final List<RedundantEntry> redundant = new ArrayList<>();
        final var conventions = fromFile.conventions();
        if (conventions.holds(Convention.PROFILE_RULES)) {
            effect(effects, Convention.PROFILE_RULES, model.roles().entrySet().stream()
                .filter(entry -> roles(entry.getValue()).anyMatch(role -> role.effective().source().kind()
                    == RoleSourceKind.CONVENTION))
                .map(entry -> entry.getKey().simpleName()).toList());
            redundant.addAll(confirmed(fromFile, model, coveredByProfile(fromFile, model, inventory), rebuild));
        }
        if (conventions.holds(Convention.TECHNICAL_PACKAGES)) {
            effect(effects, Convention.TECHNICAL_PACKAGES, added(effective, Convention.TECHNICAL_PACKAGES));
            fromFile.scope().ignorePackages().stream().filter(ConventionReportService::technical)
                .forEach(pattern -> redundant.add(new RedundantEntry("scope.ignorePackages", pattern,
                    Convention.TECHNICAL_PACKAGES.id())));
        }
        if (conventions.holds(Convention.NESTED_TYPES)) {
            effect(effects, Convention.NESTED_TYPES, model.types().keySet().stream()
                .filter(type -> type.qualifiedName().contains("$") && !model.roles().containsKey(type)
                    && model.scope().requiresRole(type))
                .map(TypeRef::simpleName).toList());
        }
        if (conventions.holds(Convention.PARTITION_PACKAGES)) {
            effect(effects, Convention.PARTITION_PACKAGES, added(effective, Convention.PARTITION_PACKAGES));
            for (final PartitionsConfig.PartitionConfig part : fromFile.partitions().entries()) {
                final String byName = ".." + ConventionService.segment(part.name()) + "..";
                if (part.packages().equals(List.of(byName)) && part.aggregates().isEmpty()
                    && part.classes().isEmpty() && part.modules().isEmpty()) {
                    redundant.add(new RedundantEntry("partitions", part.name() + ": packages " + byName,
                        Convention.PARTITION_PACKAGES.id()));
                }
            }
        }
        if (conventions.holds(Convention.PARTITION_DERIVATION) && model.partitioning() != null) {
            effect(effects, Convention.PARTITION_DERIVATION, model.partitioning().assignments().byType().values()
                .stream().filter(assignment -> DERIVED.contains(assignment.basis()))
                .map(assignment -> assignment.type().simpleName() + " → " + assignment.partition()
                    + (assignment.basis() == PartitionAssignment.Basis.DERIVED ? ""
                        : " (" + assignment.basis().name().toLowerCase(java.util.Locale.ROOT) + " "
                            + assignment.via() + ")")).toList());
        }
        if (conventions.holds(Convention.DATA_ACCESS)) {
            final DataAccessDerivation.Derived derived = DATA_ACCESS.derive(model, ClassLinks.none(), true);
            final Set<TypeRef> declared = new HashSet<>();
            final List<RedundantEntry> candidates = new ArrayList<>();
            for (final DddlensConfiguration.ClassConfig single : fromFile.classes()) {
                if (single.ignore() || single.projectionOf().isEmpty() && single.readsFrom().isEmpty()
                    && single.writesTo().isEmpty()) {
                    continue;
                }
                final TypeRef type = fromFile.resolveType(single.className(), model.types().keySet());
                declared.add(type);
                if (onlyLinks(single) && same(fromFile, model, single.projectionOf(), derived.projectionOf().get(type))
                    && same(fromFile, model, single.readsFrom(), derived.readsFrom().get(type))
                    && same(fromFile, model, single.writesTo(), derived.writesTo().get(type))) {
                    candidates.add(new RedundantEntry("classes", single.className(), Convention.DATA_ACCESS.id()));
                }
            }
            effect(effects, Convention.DATA_ACCESS, derived.types().stream().filter(type -> !declared.contains(type))
                .filter(type -> roles(model.rolesOf(type)).anyMatch(role -> role.details().projectionOf().equals(
                    derived.projectionOf().getOrDefault(type, EMPTY)) && role.details().readsFrom().equals(
                        derived.readsFrom().getOrDefault(type, EMPTY)) && role.details().writesTo().equals(
                            derived.writesTo().getOrDefault(type, EMPTY))))
                .map(TypeRef::simpleName).toList());
            redundant.addAll(confirmed(fromFile, model, candidates, rebuild));
        }
        if (conventions.holds(Convention.ADAPTER_GROUPS) && fromFile.adapters() != null) {
            final Set<TypeRef> known = model.adapters().analysedTypes();
            final Map<String, Set<TypeRef>> declared = new HashMap<>();
            fromFile.adapters().groups().forEach((group, names) -> declared.put(group, new TreeSet<>(names.stream()
                .flatMap(name -> fromFile.resolveTypes(name, known).stream()).toList())));
            final Set<TypeRef> grouped = new HashSet<>();
            declared.values().forEach(grouped::addAll);
            final Map<TypeRef, TypeRef> all = DATA_ACCESS.adapterAggregate(model, Set.of());
            effect(effects, Convention.ADAPTER_GROUPS, all.entrySet().stream()
                .filter(entry -> !grouped.contains(entry.getKey()))
                .map(entry -> entry.getKey().simpleName() + " → " + entry.getValue().simpleName()).toList());
            declared.forEach((group, members) -> {
                final Set<TypeRef> byConvention = new TreeSet<>();
                all.forEach((adapter, aggregate) -> {
                    if (aggregate.simpleName().equals(group)) {
                        byConvention.add(adapter);
                    }
                });
                if (!members.isEmpty() && members.equals(byConvention)) {
                    redundant.add(new RedundantEntry("adapters.out.groups", group, Convention.ADAPTER_GROUPS.id()));
                }
            });
        }
        final List<ConventionEntry> added = new ArrayList<>(conventions.report().added());
        added.addAll(effective.entries());
        return new ConventionReport(added, effects, conventions.switchedOff(), redundant);
    }

    /**
     * Rules and single assignments of the file that give exactly the roles the profile gives the same types.
     */
    private List<RedundantEntry> coveredByProfile(final DddlensConfiguration fromFile, final ArchitectureModel model,
            final TypeInventory inventory) {
        final Set<TypeRef> codeRoles = new HashSet<>();
        model.roles().forEach((type, roles) -> {
            if (roles(roles).anyMatch(role -> role.effective().source().kind().isCode())) {
                codeRoles.add(type);
            }
        });
        final ProfileConventionService.Result proposed = profiles.roles(inventory, fromFile.basePackage(), codeRoles,
            fromFile.conventions().profile(), model.scope(), Set.of());
        if (proposed.profile().isEmpty()) {
            return List.of();
        }
        final Map<TypeRef, Set<Role>> byProfile = new HashMap<>();
        proposed.assignments().forEach(assignment -> byProfile.computeIfAbsent(assignment.type(),
            type -> new TreeSet<>()).add(assignment.role()));
        final String coveredBy = PROFILE_RULES + proposed.profile();
        final List<RedundantEntry> redundant = new ArrayList<>();
        for (final DddlensConfiguration.ClassConfig single : fromFile.classes()) {
            if (single.ignore() || details(single)) {
                continue;
            }
            final TypeRef type = fromFile.resolveType(single.className(), model.types().keySet());
            if (new TreeSet<>(single.roles()).equals(byProfile.get(type))) {
                redundant.add(new RedundantEntry("classes", single.className(), coveredBy));
            }
        }
        for (final DddlensConfiguration.RuleConfig rule : fromFile.rules()) {
            if (rule.ignore()) {
                continue;
            }
            final List<TypeRef> matched = model.roles().entrySet().stream()
                .filter(entry -> roles(entry.getValue()).anyMatch(role -> role.effective().source().kind()
                    == RoleSourceKind.YAML_RULE && rule.id().equals(role.effective().source().ref())))
                .map(Map.Entry::getKey).toList();
            if (!matched.isEmpty() && matched.stream().allMatch(type -> byProfile.getOrDefault(type, Set.of())
                .containsAll(rule.roles()))) {
                redundant.add(new RedundantEntry("rules", rule.id(), coveredBy));
            }
        }
        return redundant;
    }

    /**
     * Keeps the covered entries whose removal changes no role: without them a weaker entry of the file, e.g. a rule
     * with role IGNORE, could decide instead of the profile. Removes the entries whose types change and checks
     * again, until the remaining ones can be left out together.
     */
    private static List<RedundantEntry> confirmed(final DddlensConfiguration fromFile, final ArchitectureModel model,
            final List<RedundantEntry> candidates, final Function<DddlensConfiguration, ArchitectureModel> rebuild) {
        if (rebuild == null || candidates.isEmpty()) {
            return candidates;
        }
        final Map<String, String> before = roleView(model);
        List<RedundantEntry> remaining = candidates;
        for (int round = 0; round < MAX_ROUNDS && !remaining.isEmpty(); round++) {
            final Set<String> rules = names(remaining, "rules");
            final Set<String> classes = names(remaining, "classes");
            final DddlensConfiguration reduced = fromFile.withRules(
                fromFile.rules().stream().filter(rule -> !rules.contains(rule.id())).toList(),
                fromFile.classes().stream().filter(single -> !classes.contains(single.className())).toList());
            final Map<String, String> after = roleView(rebuild.apply(reduced));
            final Set<String> changed = new HashSet<>();
            before.forEach((type, roles) -> {
                if (!roles.equals(after.getOrDefault(type, ""))) {
                    changed.add(type);
                }
            });
            after.keySet().stream().filter(type -> !before.containsKey(type)).forEach(changed::add);
            if (changed.isEmpty()) {
                return remaining;
            }
            remaining = remaining.stream().filter(entry -> !decides(entry, fromFile, model, changed)).toList();
        }
        return List.of();
    }

    /** Tells whether an entry of the file decides one of the given types. */
    private static boolean decides(final RedundantEntry entry, final DddlensConfiguration fromFile,
            final ArchitectureModel model, final Set<String> types) {
        if ("classes".equals(entry.section())) {
            return types.contains(fromFile.resolveType(entry.entry(), model.types().keySet()).qualifiedName());
        }
        return model.roles().entrySet().stream().filter(item -> types.contains(item.getKey().qualifiedName()))
            .anyMatch(item -> roles(item.getValue()).anyMatch(role -> role.effective().source().kind()
                == RoleSourceKind.YAML_RULE && entry.entry().equals(role.effective().source().ref())));
    }

    private static Set<String> names(final List<RedundantEntry> entries, final String section) {
        final Set<String> names = new HashSet<>();
        entries.stream().filter(entry -> section.equals(entry.section())).forEach(entry -> names.add(entry.entry()));
        return names;
    }

    /** The roles of every type with their details, without their sources. */
    private static Map<String, String> roleView(final ArchitectureModel model) {
        final Map<String, String> view = new HashMap<>();
        model.roles().forEach((type, roles) -> view.put(type.qualifiedName(), roles(roles)
            .map(role -> role.effective().role() + " " + role.effective().details()).sorted().toList().toString()));
        return view;
    }

    /** Tells whether a single assignment says nothing but its role and the aggregates it reads, writes or projects. */
    private static boolean onlyLinks(final DddlensConfiguration.ClassConfig single) {
        return single.identity() == null && single.identityOf() == null && single.aggregate() == null
            && single.valueType() == null && single.readModel() == null && !single.query();
    }

    /** Tells whether the aggregates named in the file are exactly the derived ones. */
    private static boolean same(final DddlensConfiguration fromFile, final ArchitectureModel model,
            final List<String> named, final SortedSet<TypeRef> derived) {
        final Set<TypeRef> types = new TreeSet<>();
        named.forEach(name -> types.add(fromFile.resolveType(name, model.types().keySet())));
        return types.equals(derived == null ? EMPTY : derived);
    }

    /** Tells whether a single assignment says more than its role, which the profile may not give. */
    private static boolean details(final DddlensConfiguration.ClassConfig single) {
        return single.identity() != null || single.identityOf() != null || single.aggregate() != null
            || single.valueType() != null || single.readModel() != null || !single.projectionOf().isEmpty()
            || !single.readsFrom().isEmpty() || !single.writesTo().isEmpty() || single.query();
    }

    private static Stream<ResolvedRole> roles(final ResolvedRoles roles) {
        return Stream.of(roles.dddRole(), roles.hexagonalRole()).flatMap(Optional::stream);
    }

    private static List<String> added(final ConventionService.Effective effective, final Convention convention) {
        return effective.entries().stream().filter(entry -> entry.convention() == convention)
            .map(ConventionEntry::entry).toList();
    }

    private static void effect(final List<ConventionEffect> effects, final Convention convention,
            final List<String> decided) {
        if (!decided.isEmpty()) {
            effects.add(new ConventionEffect(convention, decided.size(), decided.stream().sorted().toList()));
        }
    }

    private static boolean technical(final String pattern) {
        return Arrays.stream(pattern.split("\\.")).anyMatch(ConventionService.TECHNICAL_PACKAGES::contains);
    }
}
