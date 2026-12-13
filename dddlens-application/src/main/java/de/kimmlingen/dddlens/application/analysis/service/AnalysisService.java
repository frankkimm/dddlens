package de.kimmlingen.dddlens.application.analysis.service;

import de.kimmlingen.dddlens.application.adaptermodel.port.out.SchemaPort;
import de.kimmlingen.dddlens.application.analysis.model.AnalysisOptions;
import de.kimmlingen.dddlens.application.analysis.model.AnalysisOutcome;
import de.kimmlingen.dddlens.application.analysis.model.ConfigurationDraft;
import de.kimmlingen.dddlens.application.analysis.port.out.AnalysisExportPort;
import de.kimmlingen.dddlens.application.analysis.port.out.AnalysisReportPort;
import de.kimmlingen.dddlens.application.analysis.port.out.ArchitectureProfilePort;
import de.kimmlingen.dddlens.application.analysis.port.out.ConfigurationWriterPort;
import de.kimmlingen.dddlens.application.comparison.port.out.TextFilePort;
import de.kimmlingen.dddlens.application.diagrams.service.DocumentationService;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.BuiltModel;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.model.Provenance;
import de.kimmlingen.dddlens.application.rolemodel.model.SourceContext;
import de.kimmlingen.dddlens.application.rolemodel.model.TypeInventory;
import de.kimmlingen.dddlens.application.rolemodel.port.out.ConfigurationPort;
import de.kimmlingen.dddlens.application.rolemodel.port.out.RoleSourcePort;
import de.kimmlingen.dddlens.application.rolemodel.service.ConventionService;
import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.analysis.AdapterStructure;
import de.kimmlingen.dddlens.domain.analysis.AnalysisStatus;
import de.kimmlingen.dddlens.domain.analysis.ClassProposal;
import de.kimmlingen.dddlens.domain.analysis.ComparisonResult;
import de.kimmlingen.dddlens.domain.analysis.Confidence;
import de.kimmlingen.dddlens.domain.analysis.ConfigurationProposal;
import de.kimmlingen.dddlens.domain.analysis.IgnoreProposal;
import de.kimmlingen.dddlens.domain.analysis.ModuleEvidence;
import de.kimmlingen.dddlens.domain.analysis.ModulePartitionRule;
import de.kimmlingen.dddlens.domain.analysis.PartitionProposal;
import de.kimmlingen.dddlens.domain.analysis.PartitionRule;
import de.kimmlingen.dddlens.domain.analysis.ProfileAssessment;
import de.kimmlingen.dddlens.domain.analysis.ProfileProposal;
import de.kimmlingen.dddlens.domain.analysis.ProfileSelection;
import de.kimmlingen.dddlens.domain.analysis.ProposalComparison;
import de.kimmlingen.dddlens.domain.analysis.RoleCandidate;
import de.kimmlingen.dddlens.domain.analysis.RuleGeneralizer;
import de.kimmlingen.dddlens.domain.analysis.RuleProposal;
import de.kimmlingen.dddlens.domain.analysis.RuleSection;
import de.kimmlingen.dddlens.domain.analysis.StructureProposal;
import de.kimmlingen.dddlens.domain.analysis.TypeFacts;
import de.kimmlingen.dddlens.domain.convention.Convention;
import de.kimmlingen.dddlens.domain.convention.ConventionReport;
import de.kimmlingen.dddlens.domain.convention.ConventionSettings;
import de.kimmlingen.dddlens.domain.diagram.ImageSettings;
import de.kimmlingen.dddlens.domain.diagram.ImageSource;
import de.kimmlingen.dddlens.domain.diagram.SequenceEntries;
import de.kimmlingen.dddlens.domain.documentation.DocumentationSettings;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.process.ProcessCode;
import de.kimmlingen.dddlens.domain.process.WorkerProposal;
import de.kimmlingen.dddlens.domain.model.PackagePattern;
import de.kimmlingen.dddlens.domain.model.Scope;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypePlacement;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.module.ModuleCut;
import de.kimmlingen.dddlens.domain.module.ModuleFacts;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import de.kimmlingen.dddlens.domain.service.ModelValidator;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Proposes the configuration of one application: reads its types, chooses the architecture profile, condenses the
 * proposed roles into rules and single assignments, checks the proposal with the same flow as a later run and
 * writes configuration, proposal, report and export. An existing configuration is never written; it is compared
 * with the proposal instead.
 */
public class AnalysisService {

    /** Directory of schema migrations looked for in the analysed entries. */
    static final String CHANGELOGS = "db/changelog";

    /** Minimum number of types in a package without any role to propose ignoring it. */
    static final int IGNORE_MINIMUM = 3;

    private final DocumentationService documentation;
    private final ConfigurationPort configurationPort;
    private final List<RoleSourcePort> roleSources;
    private final List<ArchitectureProfilePort> profiles;
    private final ConfigurationWriterPort writer;
    private final AnalysisReportPort reportPort;
    private final AnalysisExportPort exportPort;
    private final TextFilePort files;
    private final SchemaPort schemaPort;
    private final String dddlensVersion;
    private final ProfileSelection selection = new ProfileSelection();
    private final RuleGeneralizer generalizer = new RuleGeneralizer();
    private final ProposalComparison comparison = new ProposalComparison();

    /**
     * Creates the service.
     *
     * @param documentation     reads the types and builds role models like a normal run
     * @param configurationPort reads an existing configuration
     * @param roleSources       role sources; those reading the code tell which types have their role already
     * @param profiles          the architecture profiles, at least one
     * @param writer            writes configuration and proposal
     * @param reportPort        renders the report
     * @param exportPort        renders the export
     * @param files             reads whether a configuration exists and writes report and export
     * @param schemaPort        finds schema migrations for the adapter section
     * @param dddlensVersion    version of dddlens, {@code null} if unknown
     */
    public AnalysisService(final DocumentationService documentation, final ConfigurationPort configurationPort,
            final List<RoleSourcePort> roleSources, final List<ArchitectureProfilePort> profiles,
            final ConfigurationWriterPort writer, final AnalysisReportPort reportPort,
            final AnalysisExportPort exportPort, final TextFilePort files, final SchemaPort schemaPort,
            final String dddlensVersion) {
        this.documentation = Objects.requireNonNull(documentation, "documentation");
        this.configurationPort = Objects.requireNonNull(configurationPort, "configurationPort");
        this.roleSources = List.copyOf(roleSources);
        this.profiles = List.copyOf(profiles);
        if (this.profiles.isEmpty()) {
            throw new IllegalArgumentException("the analysis needs at least one architecture profile");
        }
        this.writer = Objects.requireNonNull(writer, "writer");
        this.reportPort = Objects.requireNonNull(reportPort, "reportPort");
        this.exportPort = Objects.requireNonNull(exportPort, "exportPort");
        this.files = Objects.requireNonNull(files, "files");
        this.schemaPort = Objects.requireNonNull(schemaPort, "schemaPort");
        this.dddlensVersion = dddlensVersion;
    }

    /**
     * Names of the available profiles.
     *
     * @return the names, sorted
     */
    public List<String> profileNames() {
        return profiles.stream().map(ArchitectureProfilePort::name).sorted().toList();
    }

    /**
     * Analyses an application.
     *
     * @param input             class directories, archives and class path
     * @param configFile        where the normal run looks for the configuration
     * @param analysisDirectory folder of report, export and proposal
     * @param options           profile, base package and language
     * @return what was proposed and written
     * @throws DddlensException with {@link DddlensException#INVALID_INPUT} for an unknown profile, without classes or
     *                          if the base package cannot be determined; from the ports otherwise
     */
    public Analysis analyze(final AnalysisInput input, final Path configFile, final Path analysisDirectory,
            final AnalysisOptions options) {
        final TypeInventory inventory = documentation.readTypes(input);
        if (inventory.types().isEmpty()) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "No classes found in "
                + input.analysisEntries() + ".");
        }
        final String basePackage = options.basePackage() != null ? options.basePackage()
            : TypeFacts.basePackageOf(inventory.refs()).orElseThrow(() -> new DddlensException(
                DddlensException.INVALID_INPUT, "The base package cannot be determined: no package holds 90 % of"
                    + " the types. Give it with --base-package (Maven: dddlens.basePackage)."));
        final ModuleFacts modules = documentation.readModules(inventory);
        final Map<TypeRef, String> moduleOfType = documentation.moduleOfType(inventory);
        final TypeFacts facts = TypeFacts.of(basePackage, inventory.types(), codeRoles(basePackage, inventory, input))
            .withModuleLayers(new ModuleEvidence().hints(moduleOfType, modules));

        final ProfileSelection.Selection selected;
        try {
            selected = selection.select(profiles.stream().map(profile -> profile.assess(facts)).toList(),
                options.profile());
        } catch (final IllegalArgumentException e) {
            throw new DddlensException(DddlensException.INVALID_INPUT, e.getMessage(), e);
        }
        final ArchitectureProfilePort profile = profiles.stream()
            .filter(candidate -> candidate.name().equals(selected.profile())).findFirst().orElseThrow();
        final ProfileProposal proposed = profile.propose(facts);
        final List<RoleCandidate> candidates = new ModuleEvidence().apply(proposed.candidates(), moduleOfType,
            modules).stream()
            .filter(candidate -> selected.status() == AnalysisStatus.COMPLETE || candidate.reaches(Confidence.HIGH))
            .toList();
        final StructureProposal structure = structure(facts, proposed.structure(), candidates, input);
        final var condensed = generalizer.generalize(facts, candidates, exempt(facts, structure, candidates));
        final Labels labels = Labels.of(options.language());
        final List<RuleProposal> rules = condensed.rules().stream().map(rule -> rule.confidence() == Confidence.LOW
            ? rule.withComment(labels.get("analysis.comment.uncertain")) : rule).toList();
        final List<ClassProposal> classes = condensed.classes().stream().map(single ->
            single.confidence() == Confidence.LOW ? single.withComment(labels.get("analysis.comment.uncertain"))
                : single).toList();
        ConfigurationProposal proposal = new ConfigurationProposal(basePackage, selected.profile(), selected.forced(),
            selected.ranking(), structure, rules, classes, null, 0, 0, null, selected.status());
        final DddlensConfiguration configuration = configuration(proposal);

        final BuiltModel built = documentation.buildModel(configuration, inventory, input, false);
        proposal = selfCheck(proposal, built.model(), facts);
        proposal = partitions(proposal, inventory.refs(), built.model().modules().cut());
        final boolean writingUseCase = !new SequenceEntries(built.model(),
            documentation.useCaseKinds(built, input, analysisDirectory).reading()).useCases(false).isEmpty();

        ComparisonResult compared = null;
        ConventionReport conventions = null;
        String existingProblem = null;
        Path configurationWritten = null;
        Path proposalFile = null;
        final Path proposalPath = analysisDirectory.resolve(ConfigurationWriterPort.PROPOSAL_FILE);
        if (files.read(configFile).isPresent()) {
            boolean partsDeclared = false;
            try {
                final DddlensConfiguration declared = configurationPort.load(configFile);
                final BuiltModel existing = documentation.buildModel(declared, inventory, input, false);
                compared = comparison.compare(existing.model(), built.model());
                conventions = existing.configuration().conventions().report();
                partsDeclared = !declared.partitions().entries().isEmpty();
                proposal = declaredPartitions(proposal, declared, existing.model());
            } catch (final DddlensException e) {
                existingProblem = e.getMessage();
            }
            writer.write(draft(proposal, configuration, built.configuration().conventions().report(), labels,
                !partsDeclared).withCommented(processes(built.model(), labels)), proposalPath);
            proposalFile = proposalPath;
        } else {
            final ConfigurationDraft draft = draft(proposal, configuration,
                built.configuration().conventions().report(), labels, true).withCommented(processes(built.model(),
                    labels));
            try {
                writer.write(draft, configFile);
                configurationWritten = configFile;
                writer.removeProposal(proposalPath);
            } catch (final DddlensException e) {
                if (!DddlensException.FILE_EXISTS.equals(e.code())) {
                    throw e;
                }
                // The configuration appeared in the meantime: it stays, the proposal goes next to the report.
                writer.write(draft, proposalPath);
                proposalFile = proposalPath;
                existingProblem = e.getMessage();
            }
        }
        final Provenance provenance = input.provenance().withDddlensVersion(dddlensVersion);
        final AnalysisOutcome outcome = new AnalysisOutcome(proposal, compared, existingProblem,
            relative(analysisDirectory, configurationWritten), relative(analysisDirectory, proposalFile),
            writingUseCase, provenance, options, input.basis(), conventions);
        final Document report = reportPort.report(outcome);
        final Document export = exportPort.export(outcome);
        final Document page = reportPort.page(report, outcome.options().language());
        final List<Path> written = files.write(analysisDirectory, List.of(report, export, page));
        return new Analysis(outcome, configurationWritten, proposalFile, written.get(0), written.get(1));
    }

    /**
     * Types whose role comes from the code: the role sources that read markers and annotations, with a
     * configuration that names only the base package.
     */
    private Set<TypeRef> codeRoles(final String basePackage, final TypeInventory inventory,
            final AnalysisInput input) {
        final DddlensConfiguration empty = new DddlensConfiguration(DddlensConfiguration.SUPPORTED_VERSION,
            basePackage, null, null, null, null, null, null, null, null);
        final SourceContext context = new SourceContext(empty, inventory, input);
        return roleSources.stream().filter(source -> source.kind().isCode())
            .flatMap(source -> source.contribute(context).assignments().stream()).map(RoleAssignment::type)
            .filter(inventory.types()::containsKey).collect(Collectors.toCollection(TreeSet::new));
    }

    /**
     * Adds the ignored packages and the directory of the schema migrations to the structure of the profile.
     */
    private StructureProposal structure(final TypeFacts facts, final StructureProposal structure,
            final List<RoleCandidate> candidates, final AnalysisInput input) {
        final Set<TypeRef> covered = candidates.stream().map(RoleCandidate::type).collect(Collectors.toSet());
        covered.addAll(facts.codeRoles());
        if (structure.inheritRoleToSubtypes()) {
            covered.addAll(inheriting(facts, candidates));
        }
        final List<IgnoreProposal> ignored = ignoredPackages(facts, structure.scopePackages(), covered);
        StructureProposal result = structure.withIgnorePackages(ignored);
        final AdapterStructure adapters = structure.adapters();
        if (adapters != null && adapters.outPackage() != null
            && !schemaPort.foreignKeys(input, CHANGELOGS).isEmpty()) {
            result = result.withAdapters(adapters.withLiquibaseChangelogs(CHANGELOGS));
        }
        return result;
    }

    /**
     * Packages in scope with at least three types of which none gets a role; a package below an ignored one is not
     * named again.
     */
    static List<IgnoreProposal> ignoredPackages(final TypeFacts facts, final List<String> scope,
            final Set<TypeRef> covered) {
        final List<PackagePattern> patterns = scope.stream()
            .map(pattern -> PackagePattern.relativeTo(facts.basePackage(), pattern)).toList();
        final SortedMap<String, List<TypeRef>> byPackage = new TreeMap<>();
        for (final TypeInfo info : facts.types().values()) {
            final String name = info.type().packageName();
            if (info.kind() != TypeKind.ENUM && info.kind() != TypeKind.ANNOTATION && facts.inBase(info.type())
                && patterns.stream().anyMatch(pattern -> pattern.matches(name))) {
                byPackage.computeIfAbsent(facts.relativePackage(info.type()), key -> new ArrayList<>())
                    .add(info.type());
            }
        }
        final List<IgnoreProposal> result = new ArrayList<>();
        for (final String relative : byPackage.keySet()) {
            if (relative.isEmpty() || result.stream().anyMatch(ignored -> relative.startsWith(
                ignored.pattern().substring(0, ignored.pattern().length() - 2) + "."))) {
                continue;
            }
            final List<TypeRef> below = byPackage.entrySet().stream()
                .filter(entry -> entry.getKey().equals(relative) || entry.getKey().startsWith(relative + "."))
                .flatMap(entry -> entry.getValue().stream()).toList();
            if (below.size() >= IGNORE_MINIMUM && below.stream().noneMatch(covered::contains)) {
                result.add(new IgnoreProposal(relative + "..", below.size(), "no type with a role"));
            }
        }
        return result;
    }

    /**
     * Types a rule may match without a candidate: roles from the code, enums and annotations, types that inherit
     * their role from an interface, types in ignored packages.
     */
    private static Set<TypeRef> exempt(final TypeFacts facts, final StructureProposal structure,
            final List<RoleCandidate> candidates) {
        final Set<TypeRef> exempt = new TreeSet<>(facts.codeRoles());
        facts.types().values().stream().filter(info -> info.kind() == TypeKind.ENUM
            || info.kind() == TypeKind.ANNOTATION).map(TypeInfo::type).forEach(exempt::add);
        if (structure.inheritRoleToSubtypes()) {
            exempt.addAll(inheriting(facts, candidates));
        }
        final List<PackagePattern> ignored = structure.ignorePackages().stream()
            .map(proposal -> PackagePattern.relativeTo(facts.basePackage(), proposal.pattern())).toList();
        facts.types().keySet().stream().filter(type -> ignored.stream().anyMatch(pattern -> pattern.matches(
            type.packageName()))).forEach(exempt::add);
        return exempt;
    }

    /**
     * Types without candidate that implement an interface with a candidate and so inherit its role.
     */
    private static Set<TypeRef> inheriting(final TypeFacts facts, final List<RoleCandidate> candidates) {
        final Set<TypeRef> interfaces = candidates.stream().filter(candidate -> !candidate.ignore())
            .map(RoleCandidate::type).filter(type -> facts.info(type) != null
                && facts.info(type).kind() == TypeKind.INTERFACE).collect(Collectors.toSet());
        final Set<TypeRef> withCandidate = candidates.stream().map(RoleCandidate::type).collect(Collectors.toSet());
        return facts.types().keySet().stream().filter(type -> !withCandidate.contains(type))
            .filter(type -> facts.allSupertypes(type).stream().anyMatch(interfaces::contains))
            .collect(Collectors.toCollection(TreeSet::new));
    }

    /**
     * Records the result of the self-check: open types in scope, findings, the number of types in scope and of
     * those with roles from the code.
     */
    private static ConfigurationProposal selfCheck(final ConfigurationProposal proposal, final ArchitectureModel model,
            final TypeFacts facts) {
        final Scope scope = model.scope();
        final SortedSet<TypeRef> inScope = model.types().keySet().stream()
            .filter(type -> scope.requiresRole(type) && ModelValidator.needsRole(type, model.types()))
            .collect(Collectors.toCollection(TreeSet::new));
        final SortedSet<TypeRef> open = inScope.stream().filter(type -> model.rolesOf(type).isEmpty())
            .filter(type -> model.findings().stream().anyMatch(finding -> type.equals(finding.type())
                && finding.category() == de.kimmlingen.dddlens.domain.finding.FindingCategory.UNASSIGNED_IN_SCOPE))
            .collect(Collectors.toCollection(TreeSet::new));
        final int code = (int) inScope.stream().filter(facts.codeRoles()::contains).count();
        return proposal.withSelfCheck(open, List.copyOf(model.findings()), inScope.size(), code);
    }

    /**
     * Turns the proposal into a configuration with names relative to the base package.
     *
     * @param proposal the proposal
     * @return the configuration
     */
    static DddlensConfiguration configuration(final ConfigurationProposal proposal) {
        final String base = proposal.basePackage();
        final StructureProposal structure = proposal.structure();
        final var scope = new DddlensConfiguration.ScopeConfig(structure.scopePackages(),
            structure.ignorePackages().stream().map(IgnoreProposal::pattern).toList(), null);
        final var heuristics = new DddlensConfiguration.HeuristicsConfig(structure.inheritRoleToSubtypes());
        final List<DddlensConfiguration.RuleConfig> rules = proposal.rules().stream()
            .map(rule -> new DddlensConfiguration.RuleConfig(rule.id(), rule.packagePattern(), rule.kind(),
                rule.nameSuffix(), rule.supertype() == null ? null : name(base, rule.supertype()), rule.roles(),
                rule.priority(), rule.query(), rule.ignore())).toList();
        final List<DddlensConfiguration.ClassConfig> classes = proposal.classes().stream()
            .map(single -> classConfig(base, single)).toList();
        final AdapterStructure adapters = structure.adapters();
        final DddlensConfiguration.AdaptersConfig adapterConfig = adapters == null ? null
            : new DddlensConfiguration.AdaptersConfig(adapters.apiModelPackage(), adapters.inPackage(), null,
                adapters.outPackage(), adapters.portPackage(), adapters.liquibaseChangelogs(), null);
        return new DddlensConfiguration(DddlensConfiguration.SUPPORTED_VERSION, base, scope, null, heuristics, rules,
            classes, adapterConfig, PROPOSED_DIAGRAMS, PROPOSED_OUTPUT);
    }

    /**
     * Diagrams of a proposed configuration: besides the domain also the adapters and the sequences of the use cases.
     */
    private static final DddlensConfiguration.DiagramsConfig PROPOSED_DIAGRAMS =
        new DddlensConfiguration.DiagramsConfig(true, true, null, null, true, true, null);

    /**
     * Output of a proposed configuration: images of both text forms and the overview page with a switch between
     * them, so that the first run already shows pictures, and the documentation pages in the output folder.
     */
    private static final DddlensConfiguration.OutputConfig PROPOSED_OUTPUT = new DddlensConfiguration.OutputConfig(
        null, List.of("nomnoml", "plantuml", "html", DddlensConfiguration.OutputConfig.SVG), null, null, null, null,
        null, null, true, new ImageSettings(new LinkedHashSet<>(List.of(ImageSource.PLANTUML,
            ImageSource.NOMNOML)), null, null, null, null, null), null, DocumentationSettings.on());

    private static DddlensConfiguration.ClassConfig classConfig(final String base, final ClassProposal single) {
        final RoleDetails details = single.details();
        return new DddlensConfiguration.ClassConfig(name(base, single.type()), single.roles(),
            details.identityField(), details.identityOf() == null ? null : name(base, details.identityOf()),
            details.aggregate() == null ? null : name(base, details.aggregate()),
            details.valueType() == null ? null : name(base, details.valueType()),
            details.readModel() == null ? null : name(base, details.readModel()),
            names(base, details.projectionOf()), names(base, details.readsFrom()), names(base, details.writesTo()),
            details.query(), single.ignore());
    }

    /**
     * Name of a type in the configuration: relative to the base package, nested types with a dot.
     *
     * @param base the base package
     * @param type the type
     * @return the name
     */
    static String name(final String base, final TypeRef type) {
        final String packageName = type.packageName();
        final String simple = type.simpleName();
        if (packageName.equals(base)) {
            return simple;
        }
        return packageName.startsWith(base + ".") ? packageName.substring(base.length() + 1) + "." + simple
            : packageName + "." + simple;
    }

    private static List<String> names(final String base, final Collection<TypeRef> types) {
        return types.stream().map(type -> name(base, type)).toList();
    }

    /**
     * Proposes the bounded contexts when the application is cut by its subject: from its Maven modules if they are cut
     * by subject, otherwise the packages directly below the base package if they are; the proposal only goes into the
     * file, the model of the analysis stays without them.
     */
    private static ConfigurationProposal partitions(final ConfigurationProposal proposal,
            final Collection<TypeRef> types, final ModuleCut cut) {
        final List<PartitionProposal> fromModules = new ModulePartitionRule().propose(cut);
        if (!fromModules.isEmpty()) {
            return proposal.withPartitions(fromModules, null);
        }
        final PartitionRule.Result result = new PartitionRule().propose(proposal.basePackage(), types);
        return proposal.withPartitions(result.partitions(), result.reason());
    }

    /**
     * Compares the proposal with the parts the existing configuration declares; the declaration stays as it is, the
     * report and the export keep the proposal and the note names the differences, and for modules cut by subject
     * the modules spread over several declared parts or without one.
     */
    private static ConfigurationProposal declaredPartitions(final ConfigurationProposal proposal,
            final DddlensConfiguration declared, final ArchitectureModel existing) {
        if (declared.partitions().entries().isEmpty()) {
            return proposal;
        }
        final ConfigurationProposal named = declaredNames(proposal, declared);
        final List<String> hints = moduleHints(existing);
        return hints.isEmpty() ? named : named.withPartitions(named.partitions(), named.partitionNote() + "; "
            + String.join("; ", hints));
    }

    /**
     * The subjects of the modules whose types the declared parts do not keep together: spread over several parts, or
     * in none.
     */
    private static List<String> moduleHints(final ArchitectureModel model) {
        final List<String> hints = new ArrayList<>();
        final Map<String, Set<String>> partsOfModule = new HashMap<>();
        model.partitioning().assignments().byType().forEach((type, assignment) -> {
            final TypePlacement placement = model.placements().get(type);
            if (placement != null && placement.module() != null) {
                partsOfModule.computeIfAbsent(placement.module().name(), key -> new TreeSet<>())
                    .add(assignment.partition());
            }
        });
        for (final ModuleCut.Unit unit : model.modules().cut().subjects()) {
            final Set<String> parts = new TreeSet<>();
            unit.modules().forEach(module -> parts.addAll(partsOfModule.getOrDefault(module, Set.of())));
            if (parts.size() > 1) {
                hints.add("module " + unit.name() + " is spread over the parts " + String.join(", ", parts));
            } else if (parts.isEmpty()) {
                hints.add("module " + unit.name() + " has no part");
            }
        }
        return hints;
    }

    private static ConfigurationProposal declaredNames(final ConfigurationProposal proposal,
            final DddlensConfiguration declared) {
        final Set<String> names = new java.util.TreeSet<>();
        declared.partitions().entries().forEach(entry -> names.add(entry.name()));
        final Set<String> proposed = new java.util.TreeSet<>();
        proposal.partitions().forEach(partition -> proposed.add(partition.name()));
        final List<String> missing = proposed.stream().filter(name -> !names.contains(name)).toList();
        final List<String> additional = names.stream().filter(name -> !proposed.contains(name)).toList();
        final String note = "the configuration declares its parts (" + String.join(", ", names) + "); they stay"
            + (missing.isEmpty() ? "" : "; proposed but not declared: " + String.join(", ", missing))
            + (additional.isEmpty() ? "" : "; declared but not proposed: " + String.join(", ", additional));
        return proposal.withPartitions(proposal.partitions(), note);
    }

    /**
     * The commented lines about processes: where models in other repositories go, and a pattern for each class
     * registering performers whose work type is known only at run time; none if the code does nothing with processes.
     */
    private static List<String> processes(final ArchitectureModel model, final Labels labels) {
        final ProcessCode code = model.processes() != null && !model.processes().code().empty()
            ? model.processes().code() : model.adapters() == null ? ProcessCode.NONE : model.adapters().processCode();
        if (code.empty()) {
            return List.of();
        }
        final List<String> lines = new ArrayList<>();
        lines.add(labels.get("analysis.processes.sources"));
        final List<String> proposal = WorkerProposal.lines(code.openPerformers());
        if (!proposal.isEmpty()) {
            lines.add(labels.get("analysis.processes.workers"));
            lines.addAll(proposal);
        }
        return lines;
    }

    /**
     * The configuration with its comments: header, a comment at the start of each section and at rules and single
     * assignments with low confidence; the proposed bounded contexts only if the existing configuration declares no
     * parts of its own.
     */
    private ConfigurationDraft draft(final ConfigurationProposal proposal, final DddlensConfiguration configuration,
            final ConventionReport covered, final Labels labels, final boolean withPartitions) {
        final List<String> header = List.of(
            labels.get("analysis.header.generated", dddlensVersion == null ? "" : dddlensVersion,
                proposal.selectedProfile()),
            labels.get("analysis.header.report"),
            labels.get("analysis.header.uncertain"));
        final Map<String, String> ruleSections = new LinkedHashMap<>();
        RuleSection previous = null;
        for (final RuleProposal rule : proposal.rules()) {
            if (rule.section() != previous) {
                ruleSections.put(rule.id(), labels.get("analysis.section." + rule.section().name()));
                previous = rule.section();
            }
        }
        final Map<String, String> ruleComments = new LinkedHashMap<>();
        proposal.rules().stream().filter(rule -> !rule.comment().isEmpty())
            .forEach(rule -> ruleComments.put(rule.id(), rule.comment()));
        final Map<String, String> classComments = new LinkedHashMap<>();
        proposal.classes().stream().filter(single -> !single.comment().isEmpty())
            .forEach(single -> classComments.put(name(proposal.basePackage(), single.type()), single.comment()));
        final Map<String, String> ignoreComments = new LinkedHashMap<>();
        proposal.structure().ignorePackages().forEach(ignored -> ignoreComments.put(ignored.pattern(),
            labels.get("analysis.comment.ignored", ignored.types())));
        return new ConfigurationDraft(deviations(configuration, proposal.selectedProfile(), covered), header, ruleSections,
            Map.of(), ruleComments, classComments, ignoreComments, withPartitions ? proposal.partitions() : List.of());
    }

    /**
     * The configuration the file needs beside the conventions: the profile by name instead of its rules and single
     * assignments, and no ignored package the convention {@code technicalPackages} covers.
     */
    private static DddlensConfiguration deviations(final DddlensConfiguration configuration, final String profile,
            final ConventionReport covered) {
        DddlensConfiguration lean = configuration;
        if (configuration.conventions().holds(Convention.PROFILE_RULES)) {
            // only what the self-check shows the profile gives the same way; other rules and assignments stay
            final Set<String> rules = new HashSet<>();
            final Set<String> classes = new HashSet<>();
            covered.redundant().forEach(entry -> {
                if ("rules".equals(entry.section())) {
                    rules.add(entry.entry());
                } else if ("classes".equals(entry.section())) {
                    classes.add(entry.entry());
                }
            });
            lean = lean.withRules(configuration.rules().stream().filter(rule -> !rules.contains(rule.id())).toList(),
                configuration.classes().stream().filter(single -> !classes.contains(single.className())).toList())
                .withConventions(new ConventionSettings(configuration.conventions().switchedOff(), profile));
        }
        if (configuration.conventions().holds(Convention.TECHNICAL_PACKAGES)) {
            final DddlensConfiguration.ScopeConfig scope = lean.scope();
            lean = lean.withScope(new DddlensConfiguration.ScopeConfig(scope.packages(), scope.ignorePackages()
                .stream().filter(pattern -> !technical(pattern)).toList(), scope.ignoreClasses()));
        }
        return lean;
    }

    /** Tells whether a package pattern names a technical package of the convention. */
    private static boolean technical(final String pattern) {
        return Arrays.stream(pattern.split("\\.")).anyMatch(ConventionService.TECHNICAL_PACKAGES::contains);
    }

    private static String relative(final Path analysisDirectory, final Path file) {
        if (file == null) {
            return null;
        }
        final Path base = analysisDirectory.toAbsolutePath().normalize();
        final Path target = file.toAbsolutePath().normalize();
        try {
            return base.relativize(target).toString().replace('\\', '/');
        } catch (final IllegalArgumentException e) {
            return target.toString().replace('\\', '/');
        }
    }

    /**
     * Result of the analysis of one application.
     *
     * @param outcome              what report and export show
     * @param configurationWritten the configuration written, {@code null} if none
     * @param proposalFile         the proposal written, {@code null} if none
     * @param report               the report
     * @param export               the export
     */
    public record Analysis(AnalysisOutcome outcome, Path configurationWritten, Path proposalFile, Path report,
            Path export) {

        /**
         * Validates the result.
         *
         * @param outcome              not {@code null}
         * @param configurationWritten any
         * @param proposalFile         any
         * @param report               any
         * @param export               any
         */
        public Analysis {
            Objects.requireNonNull(outcome, "outcome");
        }

        /**
         * Score of the chosen profile.
         *
         * @return the score, {@code 0} if the profile was not assessed
         */
        public double score() {
            return outcome.proposal().selectedAssessment().map(ProfileAssessment::score).orElse(0.0);
        }
    }
}
