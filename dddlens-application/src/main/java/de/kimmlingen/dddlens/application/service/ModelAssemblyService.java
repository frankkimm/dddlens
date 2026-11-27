package de.kimmlingen.dddlens.application.service;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.model.PartitionsConfig;
import de.kimmlingen.dddlens.application.model.RoleSourceResult;
import de.kimmlingen.dddlens.application.model.SourceContext;
import de.kimmlingen.dddlens.application.model.TypeInventory;
import de.kimmlingen.dddlens.application.port.out.ModulePomPort;
import de.kimmlingen.dddlens.application.port.out.RelationSourcePort;
import de.kimmlingen.dddlens.application.port.out.RoleSourcePort;
import de.kimmlingen.dddlens.domain.context.ConceptualDependencyDerivation;
import de.kimmlingen.dddlens.domain.context.DeclaredPartitionRelation;
import de.kimmlingen.dddlens.domain.context.ForeignConcept;
import de.kimmlingen.dddlens.domain.context.PartitionAssignmentService;
import de.kimmlingen.dddlens.domain.context.PartitionDeclaration;
import de.kimmlingen.dddlens.domain.context.PartitionRelationDerivation;
import de.kimmlingen.dddlens.domain.context.Partitioning;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.module.ModuleFacts;
import de.kimmlingen.dddlens.domain.module.ModuleSettings;
import de.kimmlingen.dddlens.domain.model.Layer;
import de.kimmlingen.dddlens.domain.model.LayerRule;
import de.kimmlingen.dddlens.domain.model.PackagePattern;
import de.kimmlingen.dddlens.domain.model.PartRef;
import de.kimmlingen.dddlens.domain.model.Relation;
import de.kimmlingen.dddlens.domain.model.RelationDerivation;
import de.kimmlingen.dddlens.domain.model.Scope;
import de.kimmlingen.dddlens.domain.model.TypePlacement;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import de.kimmlingen.dddlens.domain.service.ModelValidator;
import de.kimmlingen.dddlens.domain.service.PlacementService;
import de.kimmlingen.dddlens.domain.service.PrecedenceRule;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Assembles the architecture model: collects role assignments from all enabled sources, resolves precedence,
 * collects relations, validates and applies strict mode.
 */
public class ModelAssemblyService {

    private final List<RoleSourcePort> roleSources;
    private final List<RelationSourcePort> relationSources;
    private final PrecedenceRule precedenceRule = new PrecedenceRule();
    private final ModelValidator validator = new ModelValidator();
    private final PartitionAssignmentService partitionAssignment = new PartitionAssignmentService();
    private final PartitionRelationDerivation partitionRelations = new PartitionRelationDerivation();
    private final ConceptualDependencyDerivation conceptualDependencies = new ConceptualDependencyDerivation();
    private final RelationDerivation relationDerivation = new RelationDerivation();
    private final ModuleFactsService moduleFacts;

    /**
     * Creates the service.
     *
     * @param roleSources     role sources
     * @param relationSources relation sources
     */
    public ModelAssemblyService(final List<RoleSourcePort> roleSources,
            final List<RelationSourcePort> relationSources) {
        this(roleSources, relationSources, null);
    }

    /**
     * Creates the service that also reads the Maven modules of the application.
     *
     * @param roleSources     role sources
     * @param relationSources relation sources
     * @param pomPort         reads the POMs of the analysed modules; {@code null} reads none
     */
    public ModelAssemblyService(final List<RoleSourcePort> roleSources,
            final List<RelationSourcePort> relationSources, final ModulePomPort pomPort) {
        this.roleSources = List.copyOf(Objects.requireNonNull(roleSources, "roleSources"));
        this.relationSources = List.copyOf(Objects.requireNonNull(relationSources, "relationSources"));
        this.moduleFacts = new ModuleFactsService(pomPort);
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
        findings.addAll(resolution.findings());

        // Types ignored by rules are only exempt from the "unassigned" check; the model keeps the configured scope,
        // because a type can match an ignoring rule and still receive a role from a rule with higher priority.
        final Scope scope = configuration.toScope(inventory.refs());
        final Set<TypeRef> ignoredTypes = new HashSet<>(scope.ignoreTypes());
        ignoredTypes.addAll(ignored);
        final var validation = validator.validate(inventory.types(), resolution.roles(),
            new Scope(scope.packages(), scope.ignorePackages(), ignoredTypes));
        findings.addAll(validation.findings());

        // Relations follow from the validated roles; further sources may add relations the code does not show.
        final ArchitectureModel withRoles = new ArchitectureModel(inventory.types(), validation.roles(), null, null,
            scope);
        final List<Relation> relations = new ArrayList<>(relationDerivation.derive(withRoles,
            configuration.toClassLinks(inventory.refs())));
        relationSources.forEach(source -> source.contribute(context).stream()
            .filter(relation -> inventory.types().containsKey(relation.from())
                && inventory.types().containsKey(relation.to()))
            .forEach(relations::add));

        return new ArchitectureModel(inventory.types(), validation.roles(), new TreeSet<>(relations),
            findings.stream().map(finding -> finding.inMode(strict))
                .collect(Collectors.toCollection(TreeSet::new)), scope);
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
            base.isEmpty() ? "application" : base, config.kind(), declarations);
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

    private static List<TypeRef> types(final List<String> names, final DddlensConfiguration configuration,
            final ArchitectureModel model) {
        return names.stream().map(name -> configuration.resolveType(name, model.types().keySet())).toList();
    }

    private static boolean isEnabled(final RoleSourceKind kind, final DddlensConfiguration configuration) {
        return switch (kind) {
            case CODE_MARKER_DLC -> configuration.sources().dlcMarkers();
            case JMOLECULES -> configuration.sources().jmolecules();
            case YAML_CLASS, YAML_RULE -> configuration.sources().yaml();
            case HEURISTIC -> true;
        };
    }
}
