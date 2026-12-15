package de.kimmlingen.dddlens.application.rolemodel.service;

import de.kimmlingen.dddlens.application.analysis.port.out.ArchitectureProfilePort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.parts.model.PartitionsConfig;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.model.RoleSourceResult;
import de.kimmlingen.dddlens.application.rolemodel.model.SourceContext;
import de.kimmlingen.dddlens.application.rolemodel.model.TypeInventory;
import de.kimmlingen.dddlens.application.rolemodel.port.out.ModulePomPort;
import de.kimmlingen.dddlens.application.rolemodel.port.out.RoleSourcePort;
import de.kimmlingen.dddlens.domain.context.ConceptualDependencyDerivation;
import de.kimmlingen.dddlens.domain.context.DeclaredPartitionRelation;
import de.kimmlingen.dddlens.domain.context.ForeignConcept;
import de.kimmlingen.dddlens.domain.context.PartitionAssignmentService;
import de.kimmlingen.dddlens.domain.context.PartitionDeclaration;
import de.kimmlingen.dddlens.domain.context.PartitionRelationDerivation;
import de.kimmlingen.dddlens.domain.context.Partitioning;
import de.kimmlingen.dddlens.domain.convention.Convention;
import de.kimmlingen.dddlens.domain.convention.ConventionReport;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.DataAccessDerivation;
import de.kimmlingen.dddlens.domain.model.Layer;
import de.kimmlingen.dddlens.domain.model.LayerRule;
import de.kimmlingen.dddlens.domain.model.PackagePattern;
import de.kimmlingen.dddlens.domain.model.PartRef;
import de.kimmlingen.dddlens.domain.model.Relation;
import de.kimmlingen.dddlens.domain.model.RelationDerivation;
import de.kimmlingen.dddlens.domain.model.Scope;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypePlacement;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.module.ModuleFacts;
import de.kimmlingen.dddlens.domain.module.ModuleSettings;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import de.kimmlingen.dddlens.domain.service.ModelValidator;
import de.kimmlingen.dddlens.domain.service.PlacementService;
import de.kimmlingen.dddlens.domain.service.PrecedenceRule;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Assembles the architecture model: collects role assignments from all enabled sources, resolves precedence,
 * collects relations, validates and applies strict mode.
 */
public class ModelAssemblyService {

    private final List<RoleSourcePort> roleSources;
    private final PrecedenceRule precedenceRule = new PrecedenceRule();
    private final ModelValidator validator = new ModelValidator();
    private final PartitionAssignmentService partitionAssignment = new PartitionAssignmentService();
    private final PartitionRelationDerivation partitionRelations = new PartitionRelationDerivation();
    private final ConceptualDependencyDerivation conceptualDependencies = new ConceptualDependencyDerivation();
    private final RelationDerivation relationDerivation = new RelationDerivation();
    private final DataAccessDerivation dataAccessDerivation = new DataAccessDerivation();
    private final ModuleFactsService moduleFacts;
    private final ProfileConventionService profileConvention;
    private final ConventionService conventions;
    private final ConventionReportService conventionReports;

    /**
     * Creates the service.
     *
     * @param roleSources role sources
     */
    public ModelAssemblyService(final List<RoleSourcePort> roleSources) {
        this(roleSources, null);
    }

    /**
     * Creates the service that also reads the Maven modules of the application.
     *
     * @param roleSources role sources
     * @param pomPort     reads the POMs of the analysed modules; {@code null} reads none
     */
    public ModelAssemblyService(final List<RoleSourcePort> roleSources, final ModulePomPort pomPort) {
        this(roleSources, pomPort, TechnologyHints.NONE);
    }

    /**
     * Creates the service that reads the Maven modules with the groups of libraries the technologies name.
     *
     * @param roleSources role sources
     * @param pomPort     reads the POMs of the analysed modules; {@code null} reads none
     * @param hints       what the technologies of the run name
     */
    public ModelAssemblyService(final List<RoleSourcePort> roleSources, final ModulePomPort pomPort,
            final TechnologyHints hints) {
        this(roleSources, pomPort, hints, List.of());
    }

    /**
     * Creates the service with the architecture profiles whose roles hold as convention {@code profileRules}.
     *
     * @param roleSources role sources
     * @param pomPort     reads the POMs of the analysed modules; {@code null} reads none
     * @param hints       what the technologies of the run name
     * @param profiles    architecture profiles; empty for none
     */
    public ModelAssemblyService(final List<RoleSourcePort> roleSources, final ModulePomPort pomPort,
            final TechnologyHints hints, final List<ArchitectureProfilePort> profiles) {
        this.roleSources = List.copyOf(Objects.requireNonNull(roleSources, "roleSources"));
        this.moduleFacts = new ModuleFactsService(pomPort, hints);
        this.profileConvention = new ProfileConventionService(profiles);
        this.conventions = new ConventionService(hints == null ? TechnologyHints.NONE : hints);
        this.conventionReports = new ConventionReportService(profileConvention);
    }

    /**
     * Adds the Maven modules of the application with the findings of their check; with fewer than two analysed
     * modules the model stays as it is.
     *
     * @param model         the model with roles, adapters and placements
     * @param configuration the configuration with the settings of the modules
     * @param strict        {@code true} to raise the findings on the direction to errors
     * @return the model with its modules
     */
    public ArchitectureModel modules(final ArchitectureModel model, final DddlensConfiguration configuration,
            final boolean strict) {
        return moduleFacts.attach(model, configuration, strict);
    }

    /**
     * Adds the Maven modules of the application with the findings of their check, and the modules of the same
     * project on the class path as not analysed; with fewer than two analysed modules the model stays as it is.
     *
     * @param model         the model with roles, adapters and placements
     * @param configuration the configuration with the settings of the modules
     * @param strict        {@code true} to raise the findings on the direction to errors
     * @param classpath     the entries of the class path
     * @return the model with its modules
     */
    public ArchitectureModel modules(final ArchitectureModel model, final DddlensConfiguration configuration,
            final boolean strict, final List<Path> classpath) {
        return moduleFacts.attach(model, configuration, strict, classpath == null ? List.of()
            : classpath.stream().map(Path::toString).toList());
    }

    /**
     * Reads the Maven modules of the analysed types with their dependencies and libraries, without layers.
     *
     * @param inventory the analysed types
     * @return the modules; {@link ModuleFacts#NONE} with fewer than two modules
     */
    public ModuleFacts readModules(final TypeInventory inventory) {
        return moduleFacts.read(inventory.types().values(), ModuleSettings.defaults());
    }

    /**
     * Tells the module of each analysed type, a class folder named by the artifact of its module.
     *
     * @param inventory the analysed types
     * @return the module by type; types without origin are missing
     */
    public Map<TypeRef, String> moduleOfType(final TypeInventory inventory) {
        return moduleFacts.moduleOfType(inventory.types().values());
    }

    /**
     * Tells what the conventions did in a run.
     *
     * @param fromFile  the configuration of the file
     * @param effective the configuration of the run with the additions of the conventions
     * @param model     the model built with it
     * @param inventory the types of the application
     * @param rebuild   builds the roles again for a configuration of the file, to check that the entries named as
     *                  covered can be left out together; {@code null} skips the check
     * @return the report
     */
    public ConventionReport conventionReport(final DddlensConfiguration fromFile,
            final ConventionService.Effective effective, final ArchitectureModel model, final TypeInventory inventory,
            final Function<DddlensConfiguration, ArchitectureModel> rebuild) {
        return conventionReports.report(fromFile, effective, model, inventory, rebuild);
    }

    /**
     * Applies the conventions that hold to the configuration of a file.
     *
     * @param configuration the configuration of the file
     * @param known         the types of the application
     * @return the configuration of the run with what the conventions added
     */
    public ConventionService.Effective effective(final DddlensConfiguration configuration,
            final Collection<TypeRef> known) {
        return conventions.apply(configuration, known);
    }

    /**
     * Assembles the model.
     *
     * @param context configuration, types and class input
     * @param strict  {@code true} to apply strict mode to all findings
     * @return the model
     */
    public ArchitectureModel assemble(final SourceContext context, final boolean strict) {
        final DddlensConfiguration configuration = context.configuration();
        final TypeInventory inventory = context.inventory();
        final List<RoleAssignment> assignments = new ArrayList<>();
        final List<Finding> findings = new ArrayList<>();
        final Set<TypeRef> ignored = new HashSet<>();
        for (final RoleSourcePort source : roleSources) {
            if (isEnabled(source.kind(), configuration)) {
                final RoleSourceResult result = source.contribute(context);
                result.assignments().stream()
                    .filter(assignment -> inventory.types().containsKey(assignment.type()))
                    .forEach(assignments::add);
                findings.addAll(result.findings());
                ignored.addAll(result.ignored());
            }
        }
        var resolution = precedenceRule.resolve(assignments);
        if (configuration.heuristics().inheritRoleToSubtypes()) {
            assignments.addAll(SubtypeRoleInheritance.derive(inventory, resolution.roles()));
            resolution = precedenceRule.resolve(assignments);
        }
        // Types ignored by rules are only exempt from the "unassigned" check; the model keeps the configured scope,
        // because a type can match an ignoring rule and still receive a role from a rule with higher priority.
        final Scope scope = configuration.toScope(inventory.refs());
        final Set<TypeRef> ignoredTypes = new HashSet<>(scope.ignoreTypes());
        ignoredTypes.addAll(ignored);
        if (configuration.conventions().holds(Convention.NESTED_TYPES)) {
            // A nested type without an own role is part of the type around it and needs no role of its own; a record
            // or enum of the domain stays for the profile, which takes it as value.
            final var resolved = resolution.roles();
            inventory.types().values().stream()
                .filter(info -> info.type().qualifiedName().contains("$"))
                .filter(info -> !resolved.containsKey(info.type()) && !ignoredTypes.contains(info.type()))
                .filter(info -> !domainValue(info, configuration.basePackage()))
                .forEach(info -> ignoredTypes.add(info.type()));
        }
        if (configuration.conventions().holds(Convention.PROFILE_RULES)) {
            // The roles of the profile come last: only for the types in scope no other source decides.
            final Set<TypeRef> decided = new HashSet<>(resolution.roles().keySet());
            decided.addAll(ignoredTypes);
            final Set<TypeRef> codeRoles = assignments.stream().filter(assignment -> assignment.source().kind()
                .isCode()).map(RoleAssignment::type).collect(Collectors.toCollection(TreeSet::new));
            final ProfileConventionService.Result profiled = profileConvention.roles(inventory,
                configuration.basePackage(), codeRoles, configuration.conventions().profile(), scope, decided);
            final List<RoleAssignment> fromProfile = profiled.assignments();
            findings.addAll(outsideAdapterNotes(profiled.findings(), configuration));
            if (!fromProfile.isEmpty()) {
                assignments.addAll(fromProfile);
                resolution = precedenceRule.resolve(assignments);
            }
        }
        findings.addAll(resolution.findings());
        final var validation = validator.validate(inventory.types(), resolution.roles(),
            new Scope(scope.packages(), scope.ignorePackages(), ignoredTypes));
        findings.addAll(validation.findings());

        // Relations follow from the validated roles.
        final ArchitectureModel withRoles = new ArchitectureModel(inventory.types(), validation.roles(), null, null,
            scope);
        final List<Relation> relations = new ArrayList<>(relationDerivation.derive(withRoles,
            configuration.toClassLinks(inventory.refs())));

        // the key figures of the code were collected while the project was read
        return new ArchitectureModel(inventory.types(), validation.roles(), new TreeSet<>(relations),
            findings.stream().map(finding -> finding.inMode(strict))
                .collect(Collectors.toCollection(TreeSet::new)), scope)
            .withCode(context.input() == null ? null : context.input().code());
    }

    /**
     * Gives ports and read models without declared links the aggregates they read, write or are projected from, as
     * the adapters and fields show them (convention {@code dataAccess}).
     *
     * @param model         the model with its adapters
     * @param configuration the configuration
     * @return the model with the derived links; unchanged if the convention is switched off
     */
    public ArchitectureModel dataAccess(final ArchitectureModel model, final DddlensConfiguration configuration) {
        if (!configuration.conventions().holds(Convention.DATA_ACCESS)) {
            return model;
        }
        return dataAccessDerivation.apply(model, configuration.toClassLinks(model.types().keySet()));
    }

    /**
     * Places every type of the model and of its adapters in a layer and a module. Types of the adapters that were
     * not analysed have no known origin and get a layer only.
     *
     * @param model         the model with its adapters
     * @param configuration configuration with base package, layers and module abbreviations
     * @return the model with the placements
     * @throws DddlensException with {@link DddlensException#INVALID_CONFIGURATION} if configured layers of the same
     *                          specificity contradict each other
     */
    public ArchitectureModel place(final ArchitectureModel model, final DddlensConfiguration configuration) {
        final List<LayerRule> layers = configuration.layers().stream()
            .map(layer -> new LayerRule(PackagePattern.relativeTo(configuration.basePackage(), layer.pattern()),
                new Layer(layer.name(), layer.abbreviation())))
            .toList();
        final Map<TypeRef, String> origins = new LinkedHashMap<>();
        model.adapters().types().forEach(type -> origins.put(type.type(), ""));
        model.adapters().entities().forEach(entity -> origins.putIfAbsent(entity.type(), ""));
        model.types().values().forEach(info -> origins.put(info.type(), info.origin()));
        try {
            return model.withPlacements(new PlacementService(configuration.basePackage(), layers,
                configuration.modules()).placements(origins, moduleFacts.moduleNames(origins.values())));
        } catch (final IllegalArgumentException e) {
            throw new DddlensException(DddlensException.INVALID_CONFIGURATION, "layers: " + e.getMessage(), e);
        }
    }

    /**
     * Divides the application into its declared parts: assigns the types, derives the relationships between the parts
     * and the uses of concepts of other systems, and adds the findings. Without declaration the model gets one
     * implicit part.
     *
     * @param model         the model with roles and adapters
     * @param configuration the configuration
     * @param strict        {@code true} to raise strict-capable warnings to errors
     * @return the model with its partitioning and the findings
     * @throws DddlensException with {@link DddlensException#INVALID_CONFIGURATION} if the declaration contradicts
     *     the model
     */
    public ArchitectureModel partition(final ArchitectureModel model, final DddlensConfiguration configuration,
            final boolean strict) {
        return partition(model, configuration, strict, false);
    }

    /**
     * Adds the declared parts like {@link #partition(ArchitectureModel, DddlensConfiguration, boolean)}; tolerant for a
     * state of the code documented with the configuration of a later state: a type the model does not have is left
     * out of parts and concepts and reported ({@code DDDLENS-134}) instead of stopping.
     *
     * @param model         the model with roles and adapters
     * @param configuration the configuration
     * @param strict        {@code true} to raise strict-capable warnings to errors
     * @param tolerant      {@code true} to leave out types the model does not have
     * @return the model with its partitioning and the findings
     * @throws DddlensException with {@link DddlensException#INVALID_CONFIGURATION} if the declaration contradicts
     *     the model
     */
    public ArchitectureModel partition(final ArchitectureModel model, final DddlensConfiguration configuration,
            final boolean strict, final boolean tolerant) {
        final PartitionsConfig config = configuration.partitions();
        final String base = configuration.basePackage();
        final List<Finding> missing = new ArrayList<>();
        final List<PartitionDeclaration> declarations = new ArrayList<>();
        for (final PartitionsConfig.PartitionConfig entry : config.entries()) {
            final String where = "partitions " + entry.name();
            final List<PackagePattern> packages = entry.packages().stream()
                .map(pattern -> PackagePattern.relativeTo(base, pattern)).toList();
            final List<TypeRef> aggregates = present(types(entry.aggregates(), configuration, model), model,
                tolerant, where, missing);
            final List<TypeRef> classes = present(types(entry.classes(), configuration, model), model, tolerant,
                where, missing);
            if (tolerant && packages.isEmpty() && aggregates.isEmpty() && classes.isEmpty()
                && entry.modules().isEmpty()) {
                // a part left without content by the types left out is no part of this state
                continue;
            }
            declarations.add(new PartitionDeclaration(entry.name(), entry.description(), entry.common(),
                entry.abbreviation(), entry.classification(), packages, aggregates, classes, entry.modules(),
                entry.location()));
        }
        final PartitionAssignmentService.Result assigned = partitionAssignment.assign(model,
            base.isEmpty() ? "application" : base, config.kind(), declarations,
            configuration.conventions().holds(Convention.PARTITION_DERIVATION));
        final PartitionRelationDerivation.Result related = partitionRelations.derive(model, assigned.assignments(),
            config.relations().stream().map(relation -> new DeclaredPartitionRelation(relation.from(), relation.to(),
                relation.kind(), relation.location())).toList());
        final List<ForeignConcept> concepts = config.concepts().stream().map(concept -> new ForeignConcept(
            concept.owner(), new TreeSet<>(present(types(concept.types(), configuration, model), model, tolerant,
                "concepts " + concept.owner(), missing)), concept.description(), concept.location())).toList();
        final ConceptualDependencyDerivation.Result conceptual = conceptualDependencies.derive(model,
            assigned.assignments(), concepts);
        final List<String> errors = new ArrayList<>(assigned.errors());
        errors.addAll(related.errors());
        errors.addAll(conceptual.errors());
        if (!errors.isEmpty()) {
            throw new DddlensException(DddlensException.INVALID_CONFIGURATION, String.join("; ", errors));
        }
        final List<Finding> findings = new ArrayList<>(missing);
        findings.addAll(assigned.findings());
        findings.addAll(related.findings());
        findings.addAll(conceptual.findings());
        final SortedMap<TypeRef, TypePlacement> placements = new TreeMap<>(model.placements());
        if (assigned.assignments().declared()) {
            assigned.assignments().byType().forEach((type, assignment) -> assigned.assignments()
                .partition(assignment.partition()).ifPresent(partition -> placements.put(type, placements
                    .getOrDefault(type, new TypePlacement(null, null)).withPart(new PartRef(partition.name(),
                        partition.abbreviation())))));
        }
        return model.withPlacements(placements).withPartitioning(new Partitioning(assigned.assignments(),
            related.relations(), concepts, conceptual.dependencies())).withFindings(findings.stream()
                .map(finding -> finding.inMode(strict)).toList());
    }

    /**
     * Resolves class names of the configuration like everywhere else: relative or qualified, nested types with
     * {@code .} or {@code $}.
     */
    /** The types the model has; in tolerant mode the others are left out and reported. */
    private static List<TypeRef> present(final List<TypeRef> types, final ArchitectureModel model,
            final boolean tolerant, final String where, final List<Finding> missing) {
        if (!tolerant) {
            return types;
        }
        final List<TypeRef> kept = new ArrayList<>();
        for (final TypeRef type : types) {
            if (model.types().containsKey(type)) {
                kept.add(type);
            } else {
                missing.add(Finding.of(FindingCategory.CONFIGURATION_TYPE_MISSING, type, type.qualifiedName(), where));
            }
        }
        return kept;
    }

    /**
     * Drops the note on an inbound adapter outside the packages of adapters for types the configured package of
     * inbound adapters covers: the configuration classifies them already.
     */
    private static List<Finding> outsideAdapterNotes(final List<Finding> notes,
            final DddlensConfiguration configuration) {
        final String inPackage = configuration.adapters() == null ? null : configuration.adapters().inPackage();
        if (inPackage == null) {
            return notes;
        }
        final PackagePattern pattern = PackagePattern.relativeTo(configuration.basePackage(), inPackage);
        return notes.stream().filter(note -> note.category() != FindingCategory.ADAPTER_OUTSIDE_PACKAGE
            || note.type() == null || !pattern.matches(note.type().packageName())).toList();
    }

    private static List<TypeRef> types(final List<String> names, final DddlensConfiguration configuration,
            final ArchitectureModel model) {
        return names.stream().map(name -> configuration.resolveType(name, model.types().keySet())).toList();
    }

    /**
     * Tells whether a nested type is a record or enum of the domain, which the profile takes as value.
     */
    private static boolean domainValue(final TypeInfo info, final String basePackage) {
        final String name = info.type().qualifiedName();
        final String relative = basePackage.isEmpty() || !name.startsWith(basePackage + ".") ? name
            : name.substring(basePackage.length() + 1);
        return (info.kind() == TypeKind.RECORD || info.kind() == TypeKind.ENUM)
            && (relative.startsWith("domain.") || relative.contains(".domain."));
    }

    private static boolean isEnabled(final RoleSourceKind kind, final DddlensConfiguration configuration) {
        return switch (kind) {
            case CODE_MARKER_DLC -> configuration.sources().dlcMarkers();
            case JMOLECULES -> configuration.sources().jmolecules();
            case YAML_CLASS, YAML_RULE -> configuration.sources().yaml();
            case HEURISTIC, CONVENTION -> true;
        };
    }
}
