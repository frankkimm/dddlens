package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.util.DefaultIndenter;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.core.util.Separators;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import de.kimmlingen.dddlens.adapter.out.output.export.json.ModelExport.ApplicationExport;
import de.kimmlingen.dddlens.adapter.out.output.export.json.ModelExport.ConceptUseExport;
import de.kimmlingen.dddlens.adapter.out.output.export.json.ModelExport.FindingExport;
import de.kimmlingen.dddlens.adapter.out.output.export.json.ModelExport.ForeignConceptExport;
import de.kimmlingen.dddlens.adapter.out.output.export.json.ModelExport.GeneratorExport;
import de.kimmlingen.dddlens.adapter.out.output.export.json.ModelExport.LayerExport;
import de.kimmlingen.dddlens.adapter.out.output.export.json.ModelExport.OverruledExport;
import de.kimmlingen.dddlens.adapter.out.output.export.json.ModelExport.PartitionExport;
import de.kimmlingen.dddlens.adapter.out.output.export.json.ModelExport.PartitionRefExport;
import de.kimmlingen.dddlens.adapter.out.output.export.json.ModelExport.PartitionRelationExport;
import de.kimmlingen.dddlens.adapter.out.output.export.json.ModelExport.PlacementExport;
import de.kimmlingen.dddlens.adapter.out.output.export.json.ModelExport.RelationExport;
import de.kimmlingen.dddlens.adapter.out.output.export.json.ModelExport.RoleExport;
import de.kimmlingen.dddlens.adapter.out.output.export.json.ModelExport.SourceExport;
import de.kimmlingen.dddlens.adapter.out.output.export.json.ModelExport.TypeExport;
import de.kimmlingen.dddlens.application.diagrams.model.DiagramImages;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.diagrams.port.out.ModelExportPort;
import de.kimmlingen.dddlens.application.diagrams.service.DiagramNaming;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.model.ExtensionInfo;
import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.context.PartitionAssignment;
import de.kimmlingen.dddlens.domain.context.Partitioning;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.Relation;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypePlacement;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.source.SourceLinks;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;

/**
 * Exports the architecture model as JSON document: the types in scope with their roles and the sources of the
 * roles, the relations, the findings and the adapters at the edges of the application. The output is deterministic: fixed order, no time stamps, no paths.
 */
public class ModelExportAdapter implements ModelExportPort {

    private static final String LINE_FEED = "\n";

    private final ObjectWriter writer;

    private final Supplier<List<ExtensionInfo>> extensions;

    /**
     * Creates the adapter.
     */
    public ModelExportAdapter() {
        this(List::of);
    }

    /**
     * Creates the adapter that names the extensions of the run as part of the generator.
     *
     * @param extensions the extensions of the run, asked for when an export is written
     */
    public ModelExportAdapter(final Supplier<List<ExtensionInfo>> extensions) {
        this.extensions = extensions;
        final DefaultIndenter indenter = new DefaultIndenter("  ", LINE_FEED);
        final DefaultPrettyPrinter printer = new DefaultPrettyPrinter()
            .withSeparators(Separators.createDefaultInstance()
                .withObjectFieldValueSpacing(Separators.Spacing.AFTER)
                .withObjectEmptySeparator("")
                .withArrayEmptySeparator(""));
        printer.indentObjectsWith(indenter);
        printer.indentArraysWith(indenter);
        this.writer = new ObjectMapper().writer(printer);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Document export(final ArchitectureModel model, final RenderingEnvironment environment) {
        return export(model, environment, List.of());
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Document export(final ArchitectureModel model, final RenderingEnvironment environment,
            final List<DiagramImages> diagrams) {
        final DddlensConfiguration configuration = environment.configuration();
        final Labels labels = Labels.of(configuration.output().language());
        final String dddlens = environment.provenance().dddlensVersion();
        final ModelExport export = new ModelExport(ModelExport.FORMAT_VERSION,
            dddlens == null ? null : new GeneratorExport(dddlens, extensions()), configuration.output().language(),
            new ApplicationExport(configuration.basePackage(), environment.provenance().applicationVersion(),
                configuration.scope().packages(),
                configuration.scope().ignorePackages(), environment.provenance().revisionCommit() == null ? null
                    : new ModelExport.RevisionExport(environment.provenance().revisionCommit(),
                        environment.provenance().revisionDirty(), SourceLinks.web(environment.provenance()
                            .sourceRepository()).orElse(null)), ModelExport.CodeExport.of(model.code())),
            BasisExport.of(environment.input().basis()),
            types(model), model.relations().stream().map(ModelExportAdapter::relation).toList(),
            model.findings().stream().map(finding -> finding(finding, labels)).toList(),
            AdaptersExport.of(model.adapters()), partitionKind(model), partitions(model), foreignConcepts(model),
            UseCasesExport.of(environment.useCaseViews()), ModulesExport.of(model.modules()),
            diagrams == null || diagrams.isEmpty() ? null : diagrams.stream().map(diagram ->
                new ModelExport.DiagramExport(
                diagram.kind(), diagram.id(), diagram.title(), diagram.subject(), diagram.nomnoml(),
                diagram.plantUml(), diagram.types(), diagram.implemented())).toList(),
            UseCasesExport.paths(environment.handovers(model).paths()), ProcessesExport.of(model.processes()));
        try {
            return new Document(DiagramNaming.of(configuration.output()).modelExportFile(),
                writer.writeValueAsString(export) + LINE_FEED);
        } catch (final JsonProcessingException e) {
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "Cannot export the model", e);
        }
    }

    /**
     * Returns the export and a copy of every version of each process model next to it, under the path the export
     * names, so that the web app can draw it.
     *
     * @param model       the model
     * @param environment the environment of the run
     * @param diagrams    the diagrams of the run
     * @return the export first, then the copies
     */
    @Override
    public List<Document> exports(final ArchitectureModel model, final RenderingEnvironment environment,
            final List<DiagramImages> diagrams) {
        final List<Document> documents = new ArrayList<>();
        documents.add(export(model, environment, diagrams));
        documents.addAll(ProcessesExport.copies(model.processes()));
        return documents;
    }

    /**
     * Types with a role and types in scope without one, as the assignment report covers them.
     */
    private static List<TypeExport> types(final ArchitectureModel model) {
        final List<TypeExport> types = new ArrayList<>();
        model.types().forEach((type, info) -> {
            final ResolvedRoles roles = model.roles().get(type);
            if (roles != null || model.scope().requiresRole(type)) {
                types.add(new TypeExport(type.qualifiedName(), info.kind().name(), roles(roles),
                    placement(model.placements().get(type)), partition(model, type), fields(info)));
            }
        });
        return types;
    }

    private static Map<String, String> fields(final TypeInfo info) {
        final Map<String, String> fields = new LinkedHashMap<>();
        info.fields().forEach(field -> fields.putIfAbsent(field.name(), field.type().qualifiedName()));
        return fields;
    }

    private static PartitionRefExport partition(final ArchitectureModel model, final TypeRef type) {
        final PartitionAssignment assignment = model.partitioning().assignments().byType().get(type);
        return assignment == null ? null : new PartitionRefExport(assignment.partition(), assignment.basis().name());
    }

    private static String partitionKind(final ArchitectureModel model) {
        return model.partitioning().declared() ? model.partitioning().assignments().kind().fileName() : null;
    }

    private static List<PartitionExport> partitions(final ArchitectureModel model) {
        final Partitioning partitioning = model.partitioning();
        if (!partitioning.declared()) {
            return null;
        }
        return partitioning.assignments().partitions().stream().map(partition -> new PartitionExport(
            partition.name(), partition.common() ? "COMMON" : "REGULAR", partition.abbreviation(),
            partition.description(), partition.classification() == null ? null
                : partition.classification().fileName(),
            partitioning.assignments().typesOf(partition.name()).size(),
            partitioning.relations().stream().filter(relation -> relation.downstream().equals(partition.name()))
                .map(relation -> new PartitionRelationExport(relation.upstream(), relation.kind() == null ? null
                    : relation.kind().name(), relation.declared(), relation.declaredOnly(),
                    relation.evidence().size())).toList())).toList();
    }

    private static List<ForeignConceptExport> foreignConcepts(final ArchitectureModel model) {
        final Partitioning partitioning = model.partitioning();
        if (partitioning.concepts().isEmpty()) {
            return null;
        }
        final Map<String, List<String>> types = new TreeMap<>();
        partitioning.concepts().forEach(concept -> types.computeIfAbsent(concept.owner(), key -> new ArrayList<>())
            .addAll(concept.types().stream().map(TypeRef::qualifiedName).toList()));
        return types.entrySet().stream().map(entry -> new ForeignConceptExport(entry.getKey(),
            entry.getValue().stream().sorted().toList(), partitioning.dependencies().stream()
                .filter(dependency -> dependency.owner().equals(entry.getKey()))
                .map(dependency -> new ConceptUseExport(dependency.partition(), dependency.concepts().stream()
                    .map(TypeRef::qualifiedName).toList(), dependency.usedBy().stream().map(TypeRef::qualifiedName)
                    .toList())).toList())).toList();
    }

    private static PlacementExport placement(final TypePlacement placement) {
        if (placement == null || placement.layer() == null && placement.module() == null) {
            return null;
        }
        return new PlacementExport(placement.layer() == null ? null
            : new LayerExport(placement.layer().name(), placement.layer().abbreviation()),
            placement.module() == null ? null : placement.module().name());
    }

    private static List<RoleExport> roles(final ResolvedRoles roles) {
        final List<RoleExport> result = new ArrayList<>();
        if (roles != null) {
            roles.dddRole().ifPresent(role -> result.add(role(role)));
            roles.hexagonalRole().ifPresent(role -> result.add(role(role)));
        }
        return result;
    }

    private static RoleExport role(final ResolvedRole role) {
        return new RoleExport(role.role().family().name(), role.role().name(), source(role.effective().source()),
            details(role.details()), role.overruled().stream()
                .map(overruled -> new OverruledExport(overruled.role().name(), source(overruled.source())))
                .toList());
    }

    private static SourceExport source(final RoleSource source) {
        return new SourceExport(source.kind().name(), source.ref(), source.priority());
    }

    private static Map<String, Object> details(final RoleDetails details) {
        final Map<String, Object> result = new TreeMap<>();
        put(result, "identityField", details.identityField());
        put(result, "identityOf", name(details.identityOf()));
        put(result, "valueType", name(details.valueType()));
        put(result, "aggregate", name(details.aggregate()));
        put(result, "readModel", name(details.readModel()));
        put(result, "diagramGroup", details.diagramGroup());
        if (details.query()) {
            result.put("query", Boolean.TRUE);
        }
        putAll(result, "projectionOf", details.projectionOf());
        putAll(result, "readsFrom", details.readsFrom());
        putAll(result, "writesTo", details.writesTo());
        return result;
    }

    private static void put(final Map<String, Object> target, final String key, final String value) {
        if (value != null && !value.isBlank()) {
            target.put(key, value);
        }
    }

    private static void putAll(final Map<String, Object> target, final String key,
            final Collection<TypeRef> types) {
        if (types != null && !types.isEmpty()) {
            target.put(key, types.stream().map(TypeRef::qualifiedName).toList());
        }
    }

    private static RelationExport relation(final Relation relation) {
        return new RelationExport(relation.from().qualifiedName(), relation.to().qualifiedName(),
            relation.kind().name(), relation.label() == null || relation.label().isBlank() ? null : relation.label(),
            relation.cardinality().name());
    }

    private static FindingExport finding(final Finding finding, final Labels labels) {
        final String key = "finding." + finding.category().code();
        final Object[] arguments = finding.arguments().toArray();
        final String message = labels.contains(key) ? labels.get(key, arguments)
            : new MessageFormat(finding.category().pattern(), Locale.ROOT).format(arguments);
        return new FindingExport(finding.category().name(), finding.category().code(), finding.severity().name(),
            name(finding.type()), message);
    }

    private static String name(final TypeRef type) {
        return type == null ? null : type.qualifiedName();
    }

    private List<ModelExport.ExtensionExport> extensions() {
        return extensions.get().stream().map(extension -> new ModelExport.ExtensionExport(extension.id(),
            extension.kind(), extension.version(), extension.origin().label(), extension.source(),
            extension.enabled())).toList();
    }
}
