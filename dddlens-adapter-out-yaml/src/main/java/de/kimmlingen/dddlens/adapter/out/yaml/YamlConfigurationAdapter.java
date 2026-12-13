package de.kimmlingen.dddlens.adapter.out.yaml;

import com.fasterxml.jackson.core.JsonLocation;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.parts.model.PartitionsConfig;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.port.out.ConfigurationPort;
import de.kimmlingen.dddlens.domain.context.Classification;
import de.kimmlingen.dddlens.domain.context.Partition;
import de.kimmlingen.dddlens.domain.context.PartitionKind;
import de.kimmlingen.dddlens.domain.convention.Convention;
import de.kimmlingen.dddlens.domain.convention.ConventionEntry;
import de.kimmlingen.dddlens.domain.convention.ConventionReport;
import de.kimmlingen.dddlens.domain.convention.ConventionSettings;
import de.kimmlingen.dddlens.domain.diagram.DiagramFamily;
import de.kimmlingen.dddlens.domain.diagram.DisplaySettings;
import de.kimmlingen.dddlens.domain.diagram.DisplayValues;
import de.kimmlingen.dddlens.domain.diagram.ImageSettings;
import de.kimmlingen.dddlens.domain.module.ModuleSettings;
import de.kimmlingen.dddlens.domain.system.RelationKind;
import de.kimmlingen.dddlens.domain.usecase.ConfiguredAccess;
import de.kimmlingen.dddlens.domain.usecase.UseCaseSelection;
import de.kimmlingen.dddlens.domain.usecase.UseCaseViewSettings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Reads {@code dddlens.yaml} (format version 1). Unknown keys, unknown roles and kinds and missing mandatory keys are
 * reported with line and column.
 */
public class YamlConfigurationAdapter implements ConfigurationPort {

    /** Package of the inbound adapters the convention diagramDefaults assumes. */
    static final String DEFAULT_IN_PACKAGE = "adapter.in..";

    /** Package of the outbound adapters the convention diagramDefaults assumes. */
    static final String DEFAULT_OUT_PACKAGE = "adapter.out..";

    /** Package of the outbound ports the convention diagramDefaults assumes, below a part or not. */
    static final String DEFAULT_PORT_PACKAGE = "application..port.out..";

    private final ObjectMapper mapper = new ObjectMapper(new YAMLFactory())
        .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .enable(DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY);

    /**
     * {@inheritDoc}.
     */
    @Override
    public DddlensConfiguration load(final Path file) {
        if (!Files.isRegularFile(file)) {
            throw new DddlensException(DddlensException.INVALID_CONFIGURATION,
                "Configuration file not found: " + file);
        }
        final ConfigurationDocument document;
        final String text;
        try {
            text = Files.readString(file, StandardCharsets.UTF_8);
            document = mapper.readValue(text, ConfigurationDocument.class);
        } catch (final JsonProcessingException e) {
            throw new DddlensException(DddlensException.INVALID_CONFIGURATION,
                describe(file, e), e);
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.INVALID_CONFIGURATION,
                "Cannot read " + file + ": " + e.getMessage(), e);
        }
        final DddlensConfiguration configuration = toConfiguration(file.getFileName().toString(), document,
            partitions(file, text, document),
            new MavenModulesSettingsReader(mapper, file.getFileName().toString(), text).read(document.mavenModules()),
            toOutput(new OutputSettingsReader(mapper, file.getFileName().toString(), text, "output"),
                new DocumentationSettingsReader(mapper, file.getFileName().toString(), text, false),
                document.output()));
        final String outputLayout = document.output() == null ? null : document.output().layout();
        final String displayLayout = document.display() == null ? null : document.display().layout();
        if (outputLayout != null && displayLayout != null && !outputLayout.equalsIgnoreCase(displayLayout)) {
            throw new DddlensException(DddlensException.INVALID_CONFIGURATION, file.getFileName()
                + ": output.layout (" + outputLayout + ") and display.layout (" + displayLayout
                + ") differ; set the layout in one place only.");
        }
        try {
            configuration.toDisplaySettings();
        } catch (final DddlensException e) {
            throw new DddlensException(DddlensException.INVALID_CONFIGURATION,
                file.getFileName() + ": " + e.getMessage(), e);
        }
        return configuration;
    }

    private static DisplaySettings toDisplay(final ConfigurationDocument.DisplayDocument doc) {
        if (doc == null) {
            return DisplaySettings.NONE;
        }
        final Map<DiagramFamily, DisplayValues> families = new EnumMap<>(DiagramFamily.class);
        putFamily(families, DiagramFamily.DOMAIN, doc.domain());
        putFamily(families, DiagramFamily.ADAPTERS, doc.adapters());
        putFamily(families, DiagramFamily.SEQUENCES, doc.sequences());
        final SortedMap<String, DisplayValues> diagrams = new TreeMap<>();
        if (doc.diagrams() != null) {
            doc.diagrams().forEach((id, level) -> diagrams.put(id,
                level == null ? DisplayValues.EMPTY : level.values()));
        }
        return new DisplaySettings(doc.values(), families, diagrams);
    }

    private static void putFamily(final Map<DiagramFamily, DisplayValues> families, final DiagramFamily family,
            final ConfigurationDocument.DisplayLevelDocument level) {
        if (level != null) {
            families.put(family, level.values());
        }
    }

    private static List<DddlensConfiguration.LayerConfig> toLayers(
            final List<ConfigurationDocument.LayerDocument> layers) {
        return layers == null ? List.of() : layers.stream()
            .map(layer -> new DddlensConfiguration.LayerConfig(layer.pattern(), layer.name(), layer.abbreviation()))
            .toList();
    }

    private static String describe(final Path file, final JsonProcessingException e) {
        final JsonLocation location = e.getLocation();
        final String position = location == null ? ""
            : " at line " + location.getLineNr() + ", column " + location.getColumnNr();
        final String reason = e instanceof UnrecognizedPropertyException unknown
            ? "unknown key '" + unknown.getPropertyName() + "'"
            : e.getOriginalMessage();
        final String path = e instanceof JsonMappingException mapping ? keyPath(mapping) : "";
        return file.getFileName() + position + (path.isEmpty() ? "" : " (" + path + ")") + ": " + reason;
    }

    private static String keyPath(final JsonMappingException e) {
        final StringBuilder path = new StringBuilder();
        for (final JsonMappingException.Reference reference : e.getPath()) {
            if (reference.getFieldName() != null) {
                path.append(path.isEmpty() ? "" : ".").append(reference.getFieldName());
            } else if (reference.getIndex() >= 0) {
                path.append('[').append(reference.getIndex()).append(']');
            }
        }
        return path.toString();
    }

    /**
     * Reads the division of the application with the positions of its entries; contradictions within the file are
     * configuration errors naming line and column.
     */
    private PartitionsConfig partitions(final Path file, final String text, final ConfigurationDocument doc) {
        final String name = file.getFileName().toString();
        final PartitionKind kind = doc.partitionKind() == null ? PartitionKind.AREA
            : PartitionKind.ofFileName(doc.partitionKind()).orElseThrow(() -> invalid(name + " (partitionKind): "
                + "unknown kind '" + doc.partitionKind() + "'; known: " + PartitionKind.fileNames()));
        final List<PartitionsConfig.PartitionConfig> entries = new ArrayList<>();
        final Set<String> names = new HashSet<>();
        final List<JsonLocation> partitionLocations = YamlLocations.entries(mapper, text, "partitions");
        final List<ConfigurationDocument.PartitionDocument> partitions = doc.partitions() == null ? List.of()
            : doc.partitions();
        for (int index = 0; index < partitions.size(); index++) {
            final ConfigurationDocument.PartitionDocument entry = partitions.get(index);
            final String location = YamlLocations.position(partitionLocations, index);
            final String at = name + (location.isEmpty() ? "" : " at " + location) + " (partitions[" + index + "]): ";
            if (!Partition.NAME.matcher(entry.name()).matches()) {
                throw invalid(at + "invalid name '" + entry.name()
                    + "'; allowed are letters, digits, blanks and ._-()");
            }
            if (!names.add(entry.name().strip())) {
                throw invalid(at + "the name " + entry.name() + " is used more than once");
            }
            if (entry.kind() != null && !"shared-kernel".equals(entry.kind().strip())) {
                throw invalid(at + "unknown kind '" + entry.kind() + "'; known: shared-kernel");
            }
            // package: names the package of the part where it differs from its name (convention partitionPackages)
            final List<String> packages = new ArrayList<>(entry.packages() == null ? List.of() : entry.packages());
            if (entry.packageName() != null && !entry.packageName().isBlank()) {
                packages.add(".." + entry.packageName().strip() + "..");
            }
            final boolean byPackage = toConventions(name, doc.conventions(), null)
                .holds(Convention.PARTITION_PACKAGES);
            if (!byPackage && packages.isEmpty() && isEmpty(entry.aggregates()) && isEmpty(entry.classes())
                && isEmpty(entry.modules())) {
                throw invalid(at + "a part needs packages, aggregates, classes or modules");
            }
            final Classification classification = entry.classification() == null ? null
                : Classification.ofFileName(entry.classification()).orElseThrow(() -> invalid(at
                    + "unknown classification '" + entry.classification() + "'; known: "
                    + Classification.fileNames()));
            entries.add(new PartitionsConfig.PartitionConfig(entry.name().strip(), entry.description(),
                entry.kind() != null, entry.abbreviation(), classification, packages, entry.aggregates(),
                entry.classes(), entry.modules(), location));
        }
        final List<PartitionsConfig.RelationConfig> relations = new ArrayList<>();
        final List<JsonLocation> relationLocations = YamlLocations.entries(mapper, text, "contextRelations");
        final List<ConfigurationDocument.ContextRelationDocument> declared = doc.contextRelations() == null
            ? List.of() : doc.contextRelations();
        for (int index = 0; index < declared.size(); index++) {
            final ConfigurationDocument.ContextRelationDocument entry = declared.get(index);
            final String location = YamlLocations.position(relationLocations, index);
            final String at = name + (location.isEmpty() ? "" : " at " + location) + " (contextRelations[" + index
                + "]): ";
            if (kind != PartitionKind.BOUNDED_CONTEXT) {
                throw invalid(at + "kinds of relationships need partitionKind: bounded-context");
            }
            final RelationKind relationKind = RelationKind.ofFileName(entry.kind()).orElseThrow(() -> invalid(at
                + "unknown kind '" + entry.kind() + "'; known: " + RelationKind.fileNames()));
            relations.add(new PartitionsConfig.RelationConfig(entry.from(), entry.to(), relationKind, location));
        }
        final List<PartitionsConfig.ForeignConceptConfig> concepts = new ArrayList<>();
        final List<JsonLocation> conceptLocations = YamlLocations.entries(mapper, text, "foreignConcepts");
        final List<ConfigurationDocument.ForeignConceptDocument> foreign = doc.foreignConcepts() == null ? List.of()
            : doc.foreignConcepts();
        for (int index = 0; index < foreign.size(); index++) {
            final ConfigurationDocument.ForeignConceptDocument entry = foreign.get(index);
            final String location = YamlLocations.position(conceptLocations, index);
            if (entry.owner().isBlank() || isEmpty(entry.types())) {
                throw invalid(name + (location.isEmpty() ? "" : " at " + location) + " (foreignConcepts[" + index
                    + "]): a concept needs an owner and at least one type");
            }
            concepts.add(new PartitionsConfig.ForeignConceptConfig(entry.owner().strip(), entry.types(),
                entry.description(), location));
        }
        final var diagrams = doc.diagrams();
        final Boolean perPartition = diagrams == null ? null : diagrams.perPartition() != null
            ? diagrams.perPartition() : diagrams.perBoundedContext();
        return new PartitionsConfig(kind, entries, relations, concepts, perPartition == null || perPartition);
    }

    private static boolean isEmpty(final List<String> values) {
        return values == null || values.isEmpty();
    }

    private static DddlensException invalid(final String message) {
        return new DddlensException(DddlensException.INVALID_CONFIGURATION, message);
    }

    private static DddlensConfiguration toConfiguration(final String name, final ConfigurationDocument doc,
            final PartitionsConfig partitions, final ModuleSettings mavenModules,
            final DddlensConfiguration.OutputConfig output) {
        final var scope = new DddlensConfiguration.ScopeConfig(doc.scope().packages(), doc.scope().ignorePackages(),
            doc.scope().ignoreClasses());
        final var sources = doc.sources() == null ? DddlensConfiguration.SourcesConfig.all()
            : new DddlensConfiguration.SourcesConfig(orTrue(doc.sources().dlcMarkers()),
                orTrue(doc.sources().jmolecules()), orTrue(doc.sources().yaml()));
        final var heuristics = doc.heuristics() == null ? DddlensConfiguration.HeuristicsConfig.none()
            : new DddlensConfiguration.HeuristicsConfig(orFalse(doc.heuristics().inheritRoleToSubtypes()));
        final List<DddlensConfiguration.RuleConfig> rules = doc.rules() == null ? List.of()
            : java.util.stream.IntStream.range(0, doc.rules().size()).mapToObj(index -> {
                final var rule = doc.rules().get(index);
                return new DddlensConfiguration.RuleConfig(rule.id() == null ? "rules[" + index + "]" : rule.id(),
                    rule.pattern(), rule.kind(), rule.nameSuffix(), rule.supertype(), rule.role().roles(),
                    rule.priority() == null ? 0 : rule.priority(), orFalse(rule.query()), rule.role().ignore());
            }).toList();
        final List<DddlensConfiguration.ClassConfig> classes = doc.classes() == null ? List.of()
            : doc.classes().stream().map(entry -> new DddlensConfiguration.ClassConfig(entry.className(),
                entry.role().roles(), entry.identity(), entry.identityOf(), entry.aggregate(), entry.valueType(),
                entry.readModel(), entry.projectionOf(),
                entry.readsFrom(), entry.writesTo(), orFalse(entry.query()), entry.role().ignore())).toList();
        final ConventionSettings conventions = toConventions(name, doc.conventions(), doc.profile());
        final boolean diagramDefaults = conventions.holds(Convention.DIAGRAM_DEFAULTS);
        return new DddlensConfiguration(doc.version(), doc.basePackage(), scope, sources, heuristics, rules, classes,
            toAdapters(doc.adapters(), diagramDefaults), toDiagrams(doc.diagrams(), doc.adapters() != null
                && diagramDefaults), output,
            toDisplay(doc.display()),
            toLayers(doc.layers()), doc.modules() == null ? null : new LinkedHashMap<>(doc.modules()), partitions,
            mavenModules, diagramDefaults ? conventions.withReport(ConventionReport.ofAdded(defaults(doc)))
                : conventions, toTables(doc.tables()), ProcessesSettingsReader.read(name, doc.processes()));
    }

    /**
     * Reads the section {@code tables}: settings of single tables by table name.
     */
    private static Map<String, DddlensConfiguration.TableConfig> toTables(
            final Map<String, ConfigurationDocument.TableDocument> tables) {
        final Map<String, DddlensConfiguration.TableConfig> result = new LinkedHashMap<>();
        if (tables != null) {
            tables.forEach((table, settings) -> result.put(table, new DddlensConfiguration.TableConfig(
                settings == null ? null : settings.handover())));
        }
        return result;
    }

    /**
     * The entries the convention {@code diagramDefaults} adds because the file leaves them out, so that the effective
     * configuration can name their origin.
     */
    private static List<ConventionEntry> defaults(final ConfigurationDocument doc) {
        final List<ConventionEntry> added = new ArrayList<>();
        final var adapters = doc.adapters();
        if (adapters == null) {
            return added;
        }
        if (adapters.in() == null || adapters.in().pattern() == null) {
            added.add(new ConventionEntry(Convention.DIAGRAM_DEFAULTS, "adapters.in.package", DEFAULT_IN_PACKAGE));
        }
        if (adapters.out() == null || adapters.out().pattern() == null) {
            added.add(new ConventionEntry(Convention.DIAGRAM_DEFAULTS, "adapters.out.package", DEFAULT_OUT_PACKAGE));
        }
        if (adapters.out() == null || adapters.out().portPackage() == null) {
            added.add(new ConventionEntry(Convention.DIAGRAM_DEFAULTS, "adapters.out.portPackage",
                DEFAULT_PORT_PACKAGE));
        }
        final var diagrams = doc.diagrams();
        if (diagrams == null || diagrams.adapters() == null) {
            added.add(new ConventionEntry(Convention.DIAGRAM_DEFAULTS, "diagrams.adapters", "true"));
        }
        if (diagrams == null || diagrams.sequences() == null) {
            added.add(new ConventionEntry(Convention.DIAGRAM_DEFAULTS, "diagrams.sequences", "true"));
        }
        return added;
    }

    /**
     * Reads the section {@code conventions} and the profile: every convention holds unless it is set to
     * {@code false}.
     */
    private static ConventionSettings toConventions(final String name,
            final Map<String, Boolean> conventions, final String profile) {
        if (conventions == null || conventions.isEmpty()) {
            return new ConventionSettings(null, profile);
        }
        final Set<Convention> off = EnumSet.noneOf(Convention.class);
        for (final Map.Entry<String, Boolean> entry : conventions.entrySet()) {
            final Convention convention = Convention.ofId(entry.getKey()).orElseThrow(() -> invalid(name
                + " (conventions): unknown convention '" + entry.getKey() + "'; known: " + Arrays.stream(
                    Convention.values()).map(Convention::id).collect(Collectors.joining(", "))));
            if (Boolean.FALSE.equals(entry.getValue())) {
                off.add(convention);
            }
        }
        return new ConventionSettings(off, profile);
    }

    /**
     * Reads the adapters; with the convention {@code diagramDefaults} the packages the file leaves out are those of
     * the hexagonal layout: {@code adapter.in..}, {@code adapter.out..} and the outbound ports below
     * {@code application} ({@code application..port.out..}, layer before or after the part).
     */
    private static DddlensConfiguration.AdaptersConfig toAdapters(final ConfigurationDocument.AdaptersDocument doc,
            final boolean defaults) {
        if (doc == null) {
            return null;
        }
        final var in = doc.in();
        final var out = doc.out();
        final String inPattern = in == null ? null : in.pattern();
        final String outPattern = out == null ? null : out.pattern();
        final String portPackage = out == null ? null : out.portPackage();
        return new DddlensConfiguration.AdaptersConfig(doc.apiModelPackage(),
            inPattern == null && defaults ? DEFAULT_IN_PACKAGE : inPattern, in == null ? null : in.exclude(),
            outPattern == null && defaults ? DEFAULT_OUT_PACKAGE : outPattern,
            portPackage == null && defaults ? DEFAULT_PORT_PACKAGE : portPackage,
            out == null || out.schema() == null ? null : out.schema().liquibaseChangelogs(),
            out == null ? null : out.groups());
    }

    /**
     * Reads the diagrams; with the convention {@code diagramDefaults} an application with adapters gets the diagrams
     * of its adapters and the sequences of its use cases unless the file says otherwise.
     */
    private static DddlensConfiguration.DiagramsConfig toDiagrams(final ConfigurationDocument.DiagramsDocument doc,
            final boolean withAdapters) {
        if (doc == null) {
            final DddlensConfiguration.DiagramsConfig defaults = DddlensConfiguration.DiagramsConfig.defaults();
            return withAdapters ? new DddlensConfiguration.DiagramsConfig(defaults.overview(), defaults.perAggregate(),
                null, null, true, true, null) : defaults;
        }
        final Map<String, List<String>> topics = new LinkedHashMap<>();
        final Map<String, List<String>> topicFlowsFrom = new LinkedHashMap<>();
        if (doc.topics() != null) {
            doc.topics().forEach((name, topic) -> {
                topics.put(name, topic.flowsTo());
                if (topic.flowsFrom() != null) {
                    topicFlowsFrom.put(name, topic.flowsFrom());
                }
            });
        }
        return new DddlensConfiguration.DiagramsConfig(orTrue(doc.overview()), orTrue(doc.perAggregate()),
            doc.aggregateFlows(), topics, or(doc.adapters(), withAdapters), or(doc.sequences(), withAdapters),
            doc.sequenceEntryPoints(), doc.aggregateFlowsFrom(), topicFlowsFrom, doc.excludeAggregates(),
            orTrue(doc.perArea()), orFalse(doc.allUseCases()), toUseCases(doc.useCases()),
            doc.areaOverviewFrom() == null ? DddlensConfiguration.DiagramsConfig.AREA_OVERVIEW_FROM
                : doc.areaOverviewFrom());
    }

    private static DddlensConfiguration.UseCasesConfig toUseCases(final ConfigurationDocument.UseCasesDocument doc) {
        if (doc == null) {
            return DddlensConfiguration.UseCasesConfig.defaults();
        }
        return new DddlensConfiguration.UseCasesConfig(orTrue(doc.enabled()),
            doc.select() == null ? null : UseCaseSelection.valueOf(doc.select().trim().toUpperCase(Locale.ROOT)),
            doc.include(), doc.exclude(), doc.maxParticipantsPerLayer() == null
                ? UseCaseViewSettings.DEFAULT_MAX_PARTICIPANTS : doc.maxParticipantsPerLayer(), toAccess(doc.access()));
    }

    private static List<DddlensConfiguration.AccessConfig> toAccess(
            final List<ConfigurationDocument.AccessDocument> entries) {
        if (entries == null) {
            return List.of();
        }
        final List<DddlensConfiguration.AccessConfig> access = new ArrayList<>();
        for (final ConfigurationDocument.AccessDocument entry : entries) {
            final String where = "diagrams.useCases.access " + entry.method();
            final Map<String, ConfiguredAccess> tables = new LinkedHashMap<>();
            if (entry.tables() != null) {
                entry.tables().forEach((table, value) -> tables.put(table,
                    DddlensConfiguration.AccessConfig.parse(value, where + " table " + table)));
            }
            access.add(new DddlensConfiguration.AccessConfig(entry.method(), entry.access() == null ? null
                : DddlensConfiguration.AccessConfig.parse(entry.access(), where), tables));
        }
        return access;
    }

    private static DddlensConfiguration.OutputConfig toOutput(final OutputSettingsReader reader,
            final DocumentationSettingsReader documentation, final ConfigurationDocument.OutputDocument doc) {
        if (doc == null) {
            return DddlensConfiguration.OutputConfig.defaults();
        }
        final List<String> formats = reader.formats(doc.formats());
        final ImageSettings images = reader.images(doc.svg());
        return new DddlensConfiguration.OutputConfig(doc.directory(), formats, doc.language(), doc.layout(),
            doc.fileNames(), doc.overviewName(), doc.title(), doc.reportName(), orTrue(doc.modelExport()), images,
            reader.page(doc.page(), formats, images, doc.fileNames()), documentation.read(doc.documentation()));
    }

    private static boolean orTrue(final Boolean value) {
        return value == null || value;
    }

    private static boolean or(final Boolean value, final boolean otherwise) {
        return value == null ? otherwise : value;
    }

    private static boolean orFalse(final Boolean value) {
        return value != null && value;
    }
}
