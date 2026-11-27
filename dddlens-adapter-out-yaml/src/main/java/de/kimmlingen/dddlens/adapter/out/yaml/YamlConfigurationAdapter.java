package de.kimmlingen.dddlens.adapter.out.yaml;

import com.fasterxml.jackson.core.JsonLocation;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.model.PartitionsConfig;
import de.kimmlingen.dddlens.application.port.out.ConfigurationPort;
import de.kimmlingen.dddlens.domain.context.Classification;
import de.kimmlingen.dddlens.domain.context.Partition;
import de.kimmlingen.dddlens.domain.context.PartitionKind;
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
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Reads {@code dddlens.yaml} (format version 1). Unknown keys, unknown roles and kinds and missing mandatory keys are
 * reported with line and column.
 */
public class YamlConfigurationAdapter implements ConfigurationPort {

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
        final DddlensConfiguration configuration = toConfiguration(document, partitions(file, text, document),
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
            if (isEmpty(entry.packages()) && isEmpty(entry.aggregates()) && isEmpty(entry.classes())
                && isEmpty(entry.modules())) {
                throw invalid(at + "a part needs packages, aggregates, classes or modules");
            }
            final Classification classification = entry.classification() == null ? null
                : Classification.ofFileName(entry.classification()).orElseThrow(() -> invalid(at
                    + "unknown classification '" + entry.classification() + "'; known: "
                    + Classification.fileNames()));
            entries.add(new PartitionsConfig.PartitionConfig(entry.name().strip(), entry.description(),
                entry.kind() != null, entry.abbreviation(), classification, entry.packages(), entry.aggregates(),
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

    private static DddlensConfiguration toConfiguration(final ConfigurationDocument doc,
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
        return new DddlensConfiguration(doc.version(), doc.basePackage(), scope, sources, heuristics, rules, classes,
            toAdapters(doc.adapters()), toDiagrams(doc.diagrams()), output, toDisplay(doc.display()),
            toLayers(doc.layers()), doc.modules() == null ? null : new LinkedHashMap<>(doc.modules()), partitions,
            mavenModules);
    }

    private static DddlensConfiguration.AdaptersConfig toAdapters(final ConfigurationDocument.AdaptersDocument doc) {
        if (doc == null) {
            return null;
        }
        final var in = doc.in();
        final var out = doc.out();
        return new DddlensConfiguration.AdaptersConfig(doc.apiModelPackage(),
            in == null ? null : in.pattern(), in == null ? null : in.exclude(),
            out == null ? null : out.pattern(), out == null ? null : out.portPackage(),
            out == null || out.schema() == null ? null : out.schema().liquibaseChangelogs(),
            out == null ? null : out.groups());
    }

    private static DddlensConfiguration.DiagramsConfig toDiagrams(final ConfigurationDocument.DiagramsDocument doc) {
        if (doc == null) {
            return DddlensConfiguration.DiagramsConfig.defaults();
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
            doc.aggregateFlows(), topics, orFalse(doc.adapters()), orFalse(doc.sequences()),
            doc.sequenceEntryPoints(), doc.aggregateFlowsFrom(), topicFlowsFrom, doc.excludeAggregates(),
            orTrue(doc.perArea()), orFalse(doc.allUseCases()), toUseCases(doc.useCases()));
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

    private static boolean orFalse(final Boolean value) {
        return value != null && value;
    }
}
