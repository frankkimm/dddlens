package de.kimmlingen.dddlens.domain.module;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Tells whether the modules of an application are cut by subject. A unit is a module, or an aggregating module with
 * the analysed modules below it. A unit holds a subject when its name names no layer and its types with a role stem
 * from at least three layers (domain, application, adapters; inbound and outbound count as one); an aggregating module
 * also when the names of its modules name at least two of these layers, e.g. {@code catalog-domain} and
 * {@code catalog-jdbc}. The application is cut by subject from two such units on; then units without a subject that at
 * least two subjects depend on are shared.
 */
public final class ModuleCutService {

    /** Fewest subjects for a cut by subject. */
    static final int MIN_SUBJECTS = 2;

    /** Fewest layers the names of the modules of an aggregating module name for a subject. */
    static final int NAMED_LAYERS = 2;

    /**
     * Words in the names of modules that name a layer besides those the check of the modules knows, e.g. in
     * {@code delivery-listeners} or {@code catalog-spring-boot-starter}.
     */
    private static final Map<String, ModuleLayer> FURTHER_WORDS = Map.of("jdbc", ModuleLayer.OUTBOUND_ADAPTER,
        "listener", ModuleLayer.INBOUND_ADAPTER, "listeners", ModuleLayer.INBOUND_ADAPTER, "event",
        ModuleLayer.DOMAIN, "events", ModuleLayer.DOMAIN, "starter", ModuleLayer.CONFIGURATION);

    /**
     * Words in the name of a module that name a layer, as name or part between {@code -}, {@code _} and {@code .};
     * {@code core} is none, as it is used for subjects as well as for layers.
     */
    static final Set<String> LAYER_WORDS = Set.of("domain", "model", "application", "app", "usecase", "usecases",
        "adapter", "adapters", "infrastructure", "infra", "persistence", "web", "rest", "api", "jpa", "db", "boot",
        "bootstrap", "config", "jdbc", "listener", "listeners", "event", "events", "starter");

    /** Layers that make a subject: domain, application and the adapters as one. */
    private static final Set<ModuleLayer> SUBJECT_LAYERS = EnumSet.of(ModuleLayer.DOMAIN, ModuleLayer.APPLICATION,
        ModuleLayer.INBOUND_ADAPTER);

    /**
     * Tells the cut of the modules.
     *
     * @param facts the modules with the layers of their types
     * @return the cut; {@link ModuleCut#NONE} if not cut by subject
     */
    public ModuleCut cut(final ModuleFacts facts) {
        final Map<String, List<ModuleInfo>> groups = new LinkedHashMap<>();
        final List<ModuleInfo> single = new ArrayList<>();
        for (final ModuleInfo module : facts.modules()) {
            if (!module.analysed()) {
                continue;
            }
            if (module.group() != null) {
                groups.computeIfAbsent(module.group(), key -> new ArrayList<>()).add(module);
            } else {
                single.add(module);
            }
        }
        final List<ModuleCut.Unit> units = new ArrayList<>();
        groups.forEach((name, members) -> {
            // an aggregating module over modules that hold a subject each is no subject of its own
            if (members.stream().anyMatch(member -> subject(unit(member.name(), List.of(member), false)))) {
                single.addAll(members);
            } else {
                units.add(unit(name, members, true));
            }
        });
        single.forEach(module -> units.add(unit(module.name(), List.of(module), false)));
        final List<ModuleCut.Unit> subjects = units.stream().filter(ModuleCutService::subject).toList();
        if (subjects.size() < MIN_SUBJECTS) {
            return ModuleCut.NONE;
        }
        final Map<String, ModuleCut.Unit> unitOf = new HashMap<>();
        units.forEach(unit -> unit.modules().forEach(module -> unitOf.put(module, unit)));
        final Map<String, Set<String>> usedBy = new HashMap<>();
        for (final ModuleDependency dependency : facts.dependencies()) {
            final ModuleCut.Unit from = unitOf.get(dependency.from());
            final ModuleCut.Unit to = unitOf.get(dependency.to());
            if (from != null && to != null && from != to && subjects.contains(from) && !subjects.contains(to)) {
                usedBy.computeIfAbsent(to.name(), key -> new TreeSet<>()).add(from.name());
            }
        }
        final List<ModuleCut.Unit> shared = units.stream().filter(unit -> !subjects.contains(unit))
            .filter(unit -> usedBy.getOrDefault(unit.name(), Set.of()).size() >= MIN_SUBJECTS).toList();
        return new ModuleCut(true, subjects, shared);
    }

    /**
     * Tells whether a name names a layer.
     *
     * @param name name of a module
     * @return {@code true} if one of its parts is a layer word
     */
    public static boolean namesLayer(final String name) {
        return name.toLowerCase(Locale.ROOT).contains("use-case")
            || Arrays.stream(name.toLowerCase(Locale.ROOT).split("[-._]")).anyMatch(LAYER_WORDS::contains);
    }

    /**
     * The layer the name of a module names: as the check of the modules reads it, then the further words, then
     * {@code use-case} for the application.
     *
     * @param name name of a module
     * @return the layer; empty if the name names none
     */
    static Optional<ModuleLayer> namedLayer(final String name) {
        final Optional<ModuleLayer> known = ModuleRuleService.suggested(name);
        if (known.isPresent()) {
            return known;
        }
        final List<String> parts = Arrays.asList(name.toLowerCase(Locale.ROOT).split("[-._]"));
        for (int index = parts.size() - 1; index >= 0; index--) {
            final ModuleLayer layer = FURTHER_WORDS.get(parts.get(index));
            if (layer != null) {
                return Optional.of(layer);
            }
        }
        return name.toLowerCase(Locale.ROOT).contains("use-case") ? Optional.of(ModuleLayer.APPLICATION)
            : Optional.empty();
    }

    private static boolean subject(final ModuleCut.Unit unit) {
        return !namesLayer(unit.name()) && (unit.layers().size() >= ModuleLayerService.PART_LAYERS
            || unit.named());
    }

    private static ModuleCut.Unit unit(final String name, final List<ModuleInfo> members, final boolean aggregating) {
        final Set<ModuleLayer> layers = EnumSet.noneOf(ModuleLayer.class);
        final Set<ModuleLayer> named = EnumSet.noneOf(ModuleLayer.class);
        final Set<String> modules = new HashSet<>();
        for (final ModuleInfo member : members) {
            modules.add(member.name());
            member.shares().forEach(share -> layers.add(merged(share.layer())));
            if (aggregating) {
                namedLayer(member.name()).map(ModuleCutService::merged).ifPresent(named::add);
            }
        }
        layers.retainAll(SUBJECT_LAYERS);
        named.retainAll(SUBJECT_LAYERS);
        final boolean byNames = layers.size() < ModuleLayerService.PART_LAYERS && named.size() >= NAMED_LAYERS;
        if (byNames) {
            layers.addAll(named);
        }
        return new ModuleCut.Unit(name, List.copyOf(modules), List.copyOf(layers), aggregating, byNames);
    }

    private static ModuleLayer merged(final ModuleLayer layer) {
        return layer.adapter() ? ModuleLayer.INBOUND_ADAPTER : layer;
    }
}
