package de.kimmlingen.dddlens.application.rolemodel.service;

import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.model.ModulePom;
import de.kimmlingen.dddlens.application.rolemodel.port.out.ModulePomPort;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.finding.Severity;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.module.ExternalDependency;
import de.kimmlingen.dddlens.domain.module.LibraryGroups;
import de.kimmlingen.dddlens.domain.module.ModuleDependency;
import de.kimmlingen.dddlens.domain.module.ModuleFacts;
import de.kimmlingen.dddlens.domain.module.ModuleInfo;
import de.kimmlingen.dddlens.domain.module.ModuleLayer;
import de.kimmlingen.dddlens.domain.module.ModuleLayerService;
import de.kimmlingen.dddlens.domain.module.ModuleRuleService;
import de.kimmlingen.dddlens.domain.module.ModuleSettings;
import de.kimmlingen.dddlens.domain.module.ModuleViolation;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.service.PlacementService;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Adds the Maven modules of the application to the model: reads the POMs next to the analysed entries, assigns each
 * module its layer from the roles of its types, checks the direction of the dependencies and adds the findings. With
 * fewer than two analysed modules the model stays as it is.
 */
public class ModuleFactsService {

    private final ModulePomPort pomPort;
    private final TechnologyHints hints;

    private final ModuleLayerService layerService = new ModuleLayerService();

    private final ModuleRuleService ruleService = new ModuleRuleService();

    /**
     * Creates the service.
     *
     * @param pomPort reads the POMs; {@code null} reads none, so that the model gets no modules
     */
    public ModuleFactsService(final ModulePomPort pomPort) {
        this(pomPort, TechnologyHints.NONE);
    }

    /**
     * Creates the service with the groups of libraries the technologies of the run name.
     *
     * @param pomPort reads the POMs; {@code null} reads none
     * @param hints   what the technologies of the run name
     */
    public ModuleFactsService(final ModulePomPort pomPort, final TechnologyHints hints) {
        this.hints = hints == null ? TechnologyHints.NONE : hints;
        this.pomPort = pomPort == null ? origins -> Map.of() : pomPort;
    }

    /**
     * Adds the modules to the model.
     *
     * @param model         the model with roles, adapters and placements
     * @param configuration the configuration with the settings of the modules
     * @param strict        {@code true} to raise the findings on the direction to errors
     * @return the model with its modules and the findings of their check
     */
    public ArchitectureModel attach(final ArchitectureModel model, final DddlensConfiguration configuration,
            final boolean strict) {
        return attach(model, configuration, strict, List.of());
    }

    /**
     * Adds the modules to the model, together with the modules of the same project that are only on the class path:
     * they appear as not analysed, with their dependencies on the other modules of the project.
     *
     * @param model         the model with roles, adapters and placements
     * @param configuration the configuration with the settings of the modules
     * @param strict        {@code true} to raise the findings on the direction to errors
     * @param classpath     the entries of the class path, as paths
     * @return the model with its modules and the findings of their check
     */
    public ArchitectureModel attach(final ArchitectureModel model, final DddlensConfiguration configuration,
            final boolean strict, final Collection<String> classpath) {
        final Map<String, String> moduleOfOrigin = moduleOfOrigin(model.types().values());
        final ModuleSettings settings = configuration.mavenModules();
        final ModuleFacts facts = read(model.types().values(), settings, classpath);
        if (!facts.active()) {
            return model;
        }
        final ModuleFacts layered = layerService.assign(facts, layerCounts(model, moduleOfOrigin), settings);
        final ModuleFacts checked = settings.check() ? ruleService.check(layered, settings)
            : layered.checked(layered.dependencies(), List.of(), layered.possibleParts());
        return model.withModules(checked).withFindings(findings(checked, settings, strict))
            .withFindings(withoutExtension(checked));
    }

    /**
     * Reads the modules of the analysed types with their dependencies and libraries, without layers.
     *
     * @param types    the analysed types with their origin
     * @param settings the settings with further groups of libraries
     * @return the modules; {@link ModuleFacts#NONE} with fewer than two modules
     */
    public ModuleFacts read(final Collection<TypeInfo> types, final ModuleSettings settings) {
        return read(types, settings, List.of());
    }

    /**
     * Reads the modules of the analysed types with their dependencies and libraries, without layers, and the
     * modules of the same project on the class path as not analysed.
     *
     * @param types     the analysed types with their origin
     * @param settings  the settings with further groups of libraries
     * @param classpath the entries of the class path, as paths
     * @return the modules; {@link ModuleFacts#NONE} with fewer than two analysed modules
     */
    public ModuleFacts read(final Collection<TypeInfo> types, final ModuleSettings settings,
            final Collection<String> classpath) {
        final Map<String, String> moduleOfOrigin = moduleOfOrigin(types);
        if (new HashSet<>(moduleOfOrigin.values()).size() < 2) {
            return ModuleFacts.NONE;
        }
        final Map<String, ModulePom> poms = new TreeMap<>();
        pomPort.read(moduleOfOrigin.keySet()).forEach((origin, pom) -> {
            final String name = moduleOfOrigin.get(origin);
            if (name != null) {
                poms.putIfAbsent(name, pom);
            }
        });
        final Set<String> analysed = new TreeSet<>(moduleOfOrigin.values());
        return facts(analysed, poms, onClasspath(analysed, poms, classpath), settings);
    }

    /**
     * Reads the POMs of the class path entries that belong to the project: class folders of a module and archives
     * whose group is the group of an analysed module. Only those POMs are read, not the ones of all libraries.
     */
    private Map<String, ModulePom> onClasspath(final Set<String> analysed, final Map<String, ModulePom> poms,
            final Collection<String> classpath) {
        if (classpath == null || classpath.isEmpty() || poms.isEmpty()) {
            return Map.of();
        }
        final Set<String> groups = new HashSet<>();
        poms.values().forEach(pom -> groups.add(pom.groupId()));
        final List<String> entries = new ArrayList<>();
        for (final String entry : classpath) {
            final String path = entry.replace('\\', '/');
            if (PlacementService.moduleName(entry) != null && (classFolder(entry)
                || groups.stream().anyMatch(group -> path.contains("/" + group.replace('.', '/') + "/")))) {
                entries.add(entry);
            }
        }
        if (entries.isEmpty()) {
            return Map.of();
        }
        final Map<String, ModulePom> project = new TreeMap<>();
        pomPort.read(entries).forEach((entry, pom) -> {
            if (groups.contains(pom.groupId()) && !analysed.contains(pom.artifactId())) {
                project.putIfAbsent(pom.artifactId(), pom);
            }
        });
        return project;
    }

    /**
     * Tells the module of each analysed type.
     *
     * @param types the analysed types with their origin
     * @return the module by type; types without origin are missing
     */
    public Map<TypeRef, String> moduleOfType(final Collection<TypeInfo> types) {
        final Map<String, String> names = moduleNames(types.stream().map(TypeInfo::origin).toList());
        final Map<TypeRef, String> modules = new HashMap<>();
        types.forEach(info -> Optional.ofNullable(info.origin()).map(names::get)
            .ifPresent(name -> modules.put(info.type(), name)));
        return modules;
    }

    /**
     * Names the module of each origin: a class folder of a module by the artifact in the POM of the module, so that
     * a module is called the same whether its classes come from the project or from an archive; an archive by its
     * file name without version.
     *
     * @param origins class folders and archives; {@code null} and blank ones are left out
     * @return the module by origin
     */
    public Map<String, String> moduleNames(final Collection<String> origins) {
        final Map<String, String> names = new TreeMap<>();
        final List<String> folders = new ArrayList<>();
        for (final String origin : origins) {
            final String name = origin == null || origin.isBlank() ? null : PlacementService.moduleName(origin);
            if (name != null) {
                names.put(origin, name);
                if (classFolder(origin)) {
                    folders.add(origin);
                }
            }
        }
        // a project of one module keeps its names, so that its outputs stay as they were
        if (!folders.isEmpty() && new HashSet<>(names.values()).size() >= 2) {
            pomPort.read(folders).forEach((origin, pom) -> names.put(origin, pom.artifactId()));
        }
        return names;
    }

    private static boolean classFolder(final String origin) {
        final String path = origin.replace('\\', '/');
        return path.endsWith("/target/classes") || path.endsWith("/target/classes/");
    }

    private Map<String, String> moduleOfOrigin(final Collection<TypeInfo> types) {
        return moduleNames(new TreeSet<>(types.stream().map(TypeInfo::origin)
            .filter(origin -> origin != null && !origin.isBlank()).toList()));
    }

    private ModuleFacts facts(final Set<String> analysed, final Map<String, ModulePom> poms,
            final Map<String, ModulePom> onClasspath, final ModuleSettings settings) {
        final Map<String, String> moduleOfCoordinate = new HashMap<>();
        final Set<String> analysedGroups = new HashSet<>();
        poms.forEach((name, pom) -> {
            moduleOfCoordinate.put(pom.coordinate(), name);
            analysedGroups.add(pom.groupId());
        });
        onClasspath.forEach((name, pom) -> moduleOfCoordinate.putIfAbsent(pom.coordinate(), name));
        final LibraryGroups groups = new LibraryGroups(hints.libraryGroups(), settings.libraryGroups());
        final Map<String, ModuleInfo> modules = new LinkedHashMap<>();
        final List<ModuleDependency> dependencies = new ArrayList<>();
        final Map<String, String> aggregating = aggregatingModules(poms);
        for (final String name : analysed) {
            final ModulePom pom = poms.get(name);
            final List<ExternalDependency> external = new ArrayList<>();
            if (pom != null) {
                for (final ModulePom.Dependency dependency : pom.dependencies()) {
                    final String target = moduleOfCoordinate.get(dependency.coordinate());
                    if (target != null && !target.equals(name)) {
                        dependencies.add(new ModuleDependency(name, target, dependency.scope(), null));
                    } else if (target == null && analysedGroups.contains(dependency.groupId())) {
                        dependencies.add(new ModuleDependency(name, dependency.artifactId(), dependency.scope(),
                            null));
                        modules.putIfAbsent(dependency.artifactId(), new ModuleInfo(dependency.artifactId(),
                            dependency.coordinate(), false, null, null, false, null));
                    } else if (target == null) {
                        external.add(new ExternalDependency(dependency.groupId(), dependency.artifactId(),
                            dependency.scope(), groups.group(dependency.groupId(), dependency.artifactId())));
                    }
                }
            }
            modules.put(name, new ModuleInfo(name, pom == null ? null : pom.coordinate(), true, external, null,
                false, null, aggregating.get(name)));
        }
        onClasspath.forEach((name, pom) -> {
            modules.putIfAbsent(name, new ModuleInfo(name, pom.coordinate(), false, null, null, false, null));
            for (final ModulePom.Dependency dependency : pom.dependencies()) {
                final String target = moduleOfCoordinate.get(dependency.coordinate());
                if (target != null && !target.equals(name)) {
                    dependencies.add(new ModuleDependency(name, target, dependency.scope(), null));
                }
            }
        });
        return new ModuleFacts(new ArrayList<>(modules.values()), dependencies, null, null);
    }

    /**
     * The aggregating module each analysed module stands in: the nearest aggregating POM above it, unless that is
     * the aggregating module of the project, the one above all analysed modules. Modules without aggregating POMs, e.g.
     * from archives, and modules directly below the one of the project have none.
     *
     * @param poms the POMs of the analysed modules by name
     * @return the aggregating module by name of the module
     */
    static Map<String, String> aggregatingModules(final Map<String, ModulePom> poms) {
        final List<List<String>> chains = poms.values().stream().map(ModulePom::aggregators)
            .filter(chain -> !chain.isEmpty()).map(chain -> chain.reversed()).toList();
        if (chains.size() < 2) {
            return Map.of();
        }
        int common = chains.stream().mapToInt(List::size).min().orElse(0);
        for (final List<String> chain : chains) {
            int same = 0;
            while (same < common && chain.get(same).equals(chains.getFirst().get(same))) {
                same++;
            }
            common = same;
        }
        final Map<String, String> groups = new HashMap<>();
        for (final Map.Entry<String, ModulePom> entry : poms.entrySet()) {
            final List<String> chain = entry.getValue().aggregators();
            if (chain.size() > common) {
                groups.put(entry.getKey(), chain.getFirst());
            }
        }
        return groups;
    }

    /**
     * Counts per module the types of each layer: a type with a role counts for the layer of its role, an adapter of
     * the adapter model without a role, also a persistence entity, for the inbound or outbound adapters.
     */
    private static Map<String, Map<ModuleLayer, Integer>> layerCounts(final ArchitectureModel model,
            final Map<String, String> moduleOfOrigin) {
        final Map<TypeRef, ModuleLayer> layerOfType = new HashMap<>();
        model.adapters().inbound().forEach(adapter -> layerOfType.put(adapter.type(), ModuleLayer.INBOUND_ADAPTER));
        model.adapters().outbound().forEach(adapter -> layerOfType.put(adapter.type(),
            ModuleLayer.OUTBOUND_ADAPTER));
        model.adapters().entities().forEach(entity -> layerOfType.put(entity.type(), ModuleLayer.OUTBOUND_ADAPTER));
        model.roles().forEach((type, roles) -> layer(roles).ifPresent(layer -> layerOfType.put(type, layer)));
        final Map<String, Map<ModuleLayer, Integer>> counts = new HashMap<>();
        layerOfType.forEach((type, layer) -> {
            final TypeInfo info = model.types().get(type);
            final String module = info == null ? null : moduleOfOrigin.get(info.origin());
            if (module != null) {
                counts.computeIfAbsent(module, key -> new EnumMap<>(ModuleLayer.class)).merge(layer, 1, Integer::sum);
            }
        });
        return counts;
    }

    /**
     * The layer of a type from its roles: an adapter role first, then the role of the domain-driven design, then the
     * hexagonal one.
     */
    private static Optional<ModuleLayer> layer(final ResolvedRoles roles) {
        final Optional<Role> hexagonal = roles.hexagonalRole().map(ResolvedRole::effective)
            .map(assignment -> assignment.role());
        final Optional<Role> ddd = roles.dddRole().map(ResolvedRole::effective).map(assignment -> assignment.role());
        if (hexagonal.filter(role -> role == Role.PRIMARY_ADAPTER || role == Role.SECONDARY_ADAPTER).isPresent()) {
            return hexagonal.flatMap(ModuleLayerService::layerOf);
        }
        return ddd.flatMap(ModuleLayerService::layerOf).or(() -> hexagonal.flatMap(ModuleLayerService::layerOf));
    }

    /**
     * Names the libraries of the analysed modules whose technology the user switched off.
     *
     * @param facts the modules
     * @return a finding per module and library
     */
    List<Finding> withoutExtension(final ModuleFacts facts) {
        final List<Finding> findings = new ArrayList<>();
        for (final ModuleInfo module : facts.modules()) {
            if (!module.analysed()) {
                continue;
            }
            for (final ExternalDependency library : module.external()) {
                final String technology = hints.switchedOffTechnology(library.groupId(), library.artifactId());
                if (technology != null) {
                    findings.add(Finding.of(FindingCategory.LIBRARY_WITHOUT_EXTENSION, null, module.name(),
                        library.groupId() + ":" + library.artifactId(), technology));
                }
            }
        }
        return findings;
    }

    private static List<Finding> findings(final ModuleFacts facts, final ModuleSettings settings,
            final boolean strict) {
        final Severity direction = strict ? Severity.ERROR : settings.severity();
        final List<Finding> findings = new ArrayList<>();
        for (final ModuleViolation violation : facts.violations()) {
            switch (violation.kind()) {
                case OUTWARD -> findings.add(new Finding(FindingCategory.MODULE_DEPENDENCY_OUTWARD, direction, null,
                    List.of(violation.module(), violation.other())));
                case ADAPTERS_COUPLED -> findings.add(new Finding(FindingCategory.ADAPTER_MODULES_COUPLED, direction,
                    null, List.of(violation.module(), violation.other())));
                case FRAMEWORK_IN_DOMAIN -> findings.add(new Finding(FindingCategory.FRAMEWORK_IN_DOMAIN_MODULE,
                    direction, null, List.of(violation.module(), violation.other())));
                case NAME_MISMATCH -> findings.add(Finding.of(FindingCategory.MODULE_NAME_MISMATCH, null,
                    violation.module(), violation.other()));
                case UNDETERMINED -> findings.add(Finding.of(FindingCategory.MODULE_LAYER_UNDETERMINED, null,
                    violation.module(), describe(facts.module(violation.module()).orElseThrow())));
                default -> throw new IllegalStateException("unknown kind " + violation.kind());
            }
        }
        return findings;
    }

    /**
     * Describes the layer of a module that is not checked, e.g. {@code mixed (DOMAIN 45 %, APPLICATION 40 %)}.
     */
    static String describe(final ModuleInfo module) {
        if (module.shares().isEmpty()) {
            return "undetermined (no type with a role)";
        }
        return "mixed (" + module.shares().stream().map(share -> share.layer().name() + " " + share.percent() + " %")
            .collect(Collectors.joining(", ")) + ")";
    }
}
