package de.kimmlingen.dddlens.domain.module;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Checks the dependencies of the modules: they point inwards (adapters and configuration to the application, the
 * application to the domain), adapter modules do not depend on each other, the domain module uses no framework. An
 * inbound adapter may depend on the configuration, as an entry point that starts the wiring.
 * Modules whose layer is mixed or undetermined, and modules not analysed, are not checked. Further hints: a name that
 * suggests another layer, a layer that cannot be told; not for a mixed module that holds a subject in an application
 * cut by subject.
 */
public final class ModuleRuleService {

    private static final Set<String> ADAPTER_PARTS = Set.of("adapter", "adapters", "infrastructure");

    private static final Set<String> INBOUND_PARTS = Set.of("in", "inbound", "primary");

    private static final Set<String> OUTBOUND_PARTS = Set.of("out", "outbound", "secondary");

    private static final Map<String, ModuleLayer> NAME_PARTS = Map.ofEntries(
        Map.entry("domain", ModuleLayer.DOMAIN), Map.entry("model", ModuleLayer.DOMAIN),
        Map.entry("core", ModuleLayer.DOMAIN), Map.entry("application", ModuleLayer.APPLICATION),
        Map.entry("usecase", ModuleLayer.APPLICATION), Map.entry("usecases", ModuleLayer.APPLICATION),
        Map.entry("web", ModuleLayer.INBOUND_ADAPTER), Map.entry("rest", ModuleLayer.INBOUND_ADAPTER),
        Map.entry("api", ModuleLayer.INBOUND_ADAPTER), Map.entry("persistence", ModuleLayer.OUTBOUND_ADAPTER),
        Map.entry("jpa", ModuleLayer.OUTBOUND_ADAPTER), Map.entry("db", ModuleLayer.OUTBOUND_ADAPTER),
        Map.entry("boot", ModuleLayer.CONFIGURATION), Map.entry("bootstrap", ModuleLayer.CONFIGURATION),
        Map.entry("config", ModuleLayer.CONFIGURATION));

    /**
     * Checks the modules.
     *
     * @param facts    the modules with their layers
     * @param settings the settings with the libraries the domain module may use
     * @return the facts with the assessed dependencies, the findings and the possible parts
     */
    public ModuleFacts check(final ModuleFacts facts, final ModuleSettings settings) {
        final List<ModuleDependency> assessed = new ArrayList<>();
        final List<ModuleViolation> violations = new ArrayList<>();
        final Set<String> coupled = new HashSet<>();
        for (final ModuleDependency dependency : facts.dependencies()) {
            final Optional<ModuleInfo> from = facts.module(dependency.from());
            final Optional<ModuleInfo> to = facts.module(dependency.to());
            final ModuleDependency.Assessment assessment = assessment(from, to);
            assessed.add(dependency.assessed(assessment));
            if (assessment == ModuleDependency.Assessment.OUTWARD) {
                violations.add(new ModuleViolation(ModuleViolation.Kind.OUTWARD, dependency.from(),
                    dependency.to()));
            } else if (assessment == ModuleDependency.Assessment.ADAPTERS_COUPLED) {
                final String pair = dependency.from().compareTo(dependency.to()) < 0
                    ? dependency.from() + "|" + dependency.to() : dependency.to() + "|" + dependency.from();
                if (coupled.add(pair)) {
                    final String[] modules = pair.split("\\|");
                    violations.add(new ModuleViolation(ModuleViolation.Kind.ADAPTERS_COUPLED, modules[0],
                        modules[1]));
                }
            }
        }
        for (final ModuleInfo module : facts.modules()) {
            if (!module.analysed()) {
                continue;
            }
            if (module.layer() == ModuleLayer.DOMAIN) {
                for (final ExternalDependency library : module.external()) {
                    if (library.group().blockedInDomain() && !allowed(library, settings)) {
                        violations.add(new ModuleViolation(ModuleViolation.Kind.FRAMEWORK_IN_DOMAIN,
                            module.name(), library.coordinate() + " (" + library.group().name() + ")"));
                    }
                }
            }
            if (module.layer() == ModuleLayer.MIXED && facts.cut().inSubject(module.name())) {
                // a module that holds a subject has types of several layers on purpose
                continue;
            }
            if (module.layer() == ModuleLayer.MIXED || module.layer() == ModuleLayer.UNDETERMINED) {
                violations.add(new ModuleViolation(ModuleViolation.Kind.UNDETERMINED, module.name(), null));
            } else if (!module.configured()) {
                suggested(module.name()).filter(layer -> layer != module.layer()).ifPresent(layer -> violations.add(
                    new ModuleViolation(ModuleViolation.Kind.NAME_MISMATCH, module.name(), module.layer().name())));
            }
        }
        return facts.checked(assessed, violations, facts.possibleParts());
    }

    private static ModuleDependency.Assessment assessment(final Optional<ModuleInfo> from,
            final Optional<ModuleInfo> to) {
        if (from.isEmpty() || to.isEmpty() || !from.get().analysed() || !to.get().analysed()
            || from.get().layer() == null || to.get().layer() == null || !from.get().layer().checked()
            || !to.get().layer().checked()) {
            return ModuleDependency.Assessment.NOT_ASSESSED;
        }
        final ModuleLayer source = from.get().layer();
        final ModuleLayer target = to.get().layer();
        if (source.adapter() && target.adapter()) {
            return ModuleDependency.Assessment.ADAPTERS_COUPLED;
        }
        // An entry point, e.g. a command line or a build plugin, starts the wiring of the application.
        if (source == ModuleLayer.INBOUND_ADAPTER && target == ModuleLayer.CONFIGURATION) {
            return ModuleDependency.Assessment.OK;
        }
        return target.level() > source.level() ? ModuleDependency.Assessment.OUTWARD
            : ModuleDependency.Assessment.OK;
    }

    private static boolean allowed(final ExternalDependency library, final ModuleSettings settings) {
        return settings.domainAllowed().stream().anyMatch(prefix -> LibraryGroups.matches(prefix,
            library.groupId(), library.coordinate()));
    }

    /**
     * The layer the name of a module suggests: from its parts separated by hyphens or dots. A name with an adapter part
     * ({@code adapter}, {@code infrastructure}) and a direction ({@code in}, {@code out} and synonyms) is an adapter of
     * that direction, whatever follows, e.g. {@code shop-adapter-out-core}. Otherwise the last part that names a layer
     * decides; empty if none does.
     *
     * @param name the name of the module
     * @return the layer, empty if the name suggests none
     */
    public static Optional<ModuleLayer> suggested(final String name) {
        final List<String> parts = Arrays.asList(name.toLowerCase(Locale.ROOT).split("[-._]"));
        if (parts.stream().anyMatch(ADAPTER_PARTS::contains)) {
            if (parts.stream().anyMatch(INBOUND_PARTS::contains)) {
                return Optional.of(ModuleLayer.INBOUND_ADAPTER);
            }
            if (parts.stream().anyMatch(OUTBOUND_PARTS::contains)) {
                return Optional.of(ModuleLayer.OUTBOUND_ADAPTER);
            }
        }
        for (int index = parts.size() - 1; index >= 0; index--) {
            final ModuleLayer layer = NAME_PARTS.get(parts.get(index));
            if (layer != null) {
                return Optional.of(layer);
            }
        }
        return Optional.empty();
    }
}
