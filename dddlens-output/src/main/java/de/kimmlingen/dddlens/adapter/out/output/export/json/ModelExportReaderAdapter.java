package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.databind.JsonNode;
import de.kimmlingen.dddlens.application.comparison.port.out.ModelExportReaderPort;
import de.kimmlingen.dddlens.domain.export.ExportedApplication;
import de.kimmlingen.dddlens.domain.export.ExportedEdges;
import de.kimmlingen.dddlens.domain.export.ExportedEdges.Inbound;
import de.kimmlingen.dddlens.domain.export.ExportedEdges.Interface;
import de.kimmlingen.dddlens.domain.export.ExportedEdges.Outbound;
import de.kimmlingen.dddlens.domain.export.ExportedFinding;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.export.ExportedOperation;
import de.kimmlingen.dddlens.domain.export.ExportedRelation;
import de.kimmlingen.dddlens.domain.export.ExportedRole;
import de.kimmlingen.dddlens.domain.export.ExportedType;
import de.kimmlingen.dddlens.domain.export.ExportedViews;
import de.kimmlingen.dddlens.domain.model.CodeFacts;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;

import static de.kimmlingen.dddlens.adapter.out.output.export.json.JsonTree.list;
import static de.kimmlingen.dddlens.adapter.out.output.export.json.JsonTree.text;
import static de.kimmlingen.dddlens.adapter.out.output.export.json.JsonTree.texts;

/**
 * Reads a model export ({@code model.json}) as written by {@link ModelExportAdapter}, also one of an earlier dddlens
 * version: unknown fields and values are ignored or kept as text, missing sections stay empty, as the format promises
 * to readers.
 */
public class ModelExportReaderAdapter implements ModelExportReaderPort {

    /**
     * Creates the adapter.
     */
    public ModelExportReaderAdapter() {
        // stateless
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ExportedModel read(final String json, final String label) {
        final JsonNode root = JsonTree.parse(json, label, ModelExport.FORMAT_VERSION);
        final JsonNode application = root.path("application");
        final JsonNode revision = application.path("revision");
        final JsonNode adapters = root.get("adapters");
        return new ExportedModel(label, root.path("formatVersion").asInt(), text(root.path("generator"), "dddlens"),
            text(root, "language"),
            new ExportedApplication(text(application, "basePackage"), text(application, "version"),
                texts(application, "scope"), texts(application, "ignoredPackages"), text(revision, "commit"),
                revision.path("dirty").asBoolean(false), code(application.get("code")), text(revision, "repository")),
            list(root, "types", ModelExportReaderAdapter::type),
            list(root, "relations", ModelExportReaderAdapter::relation),
            list(root, "findings", ModelExportReaderAdapter::finding),
            adapters == null || adapters.isNull() ? null : edges(adapters), views(root));
    }

    /** The key figures of the code; {@code null} for an export without them. */
    private static CodeFacts code(final JsonNode code) {
        if (code == null || code.isNull()) {
            return null;
        }
        final List<CodeFacts.SourceFile> largest = new ArrayList<>();
        code.path("largest").forEach(file -> largest.add(new CodeFacts.SourceFile(file.path("type").asText(),
            file.path("lines").asLong())));
        return new CodeFacts(code.path("files").asInt(), code.path("lines").asLong(), largest);
    }

    private static ExportedViews views(final JsonNode root) {
        final Map<String, String> typeParts = new TreeMap<>();
        final Map<String, String> bases = new TreeMap<>();
        root.path("types").forEach(type -> {
            final String part = text(type.path("partition"), "name");
            if (part != null) {
                typeParts.put(text(type, "name"), part);
                final String basis = text(type.path("partition"), "basis");
                if (basis != null) {
                    bases.put(text(type, "name"), basis);
                }
            }
        });
        final JsonNode modules = root.path("modules");
        return ExportedViews.of(text(root, "partitionKind"),
            list(root, "partitions", partition -> new ExportedViews.Partition(text(partition, "name"),
                text(partition, "abbreviation"), text(partition, "kind"), text(partition, "description"),
                text(partition, "classification"), partition.path("types").asInt(0),
                list(partition, "relations", use -> new ExportedViews.PartitionUse(text(use, "upstream"),
                    text(use, "kind"), use.path("declared").asBoolean(false), use.path("evidence").asInt(0))))),
            typeParts, list(root, "useCases", ModelExportReaderAdapter::useCase),
            list(modules, "modules", module -> new ExportedViews.Module(text(module, "name"),
                text(module, "coordinate"), module.path("analysed").asBoolean(false), text(module, "layer"),
                module.path("configured").asBoolean(false))),
            list(modules, "dependencies", dependency -> new ExportedViews.ModuleDependency(text(dependency, "from"),
                text(dependency, "to"), text(dependency, "scope"), text(dependency, "assessment"))),
            list(root, "diagrams", diagram -> new ExportedViews.Diagram(text(diagram, "kind"), text(diagram, "id"),
                text(diagram, "title"), text(diagram, "subject"), text(diagram, "nomnoml"),
                text(diagram, "plantUml"), texts(diagram, "types"), texts(diagram, "implements"))))
            .withPartBases(bases)
            .withHandoverPaths(list(root, "handoverPaths", path -> new ExportedViews.HandoverPath(text(path, "channel"),
                text(path, "sender"), texts(path, "triggers"), list(path, "handovers",
                    handover -> new ExportedViews.Handover(text(handover, "table"), text(handover, "writer"),
                        text(handover, "reader"))), texts(path, "messageTypes"))))
            .withProcesses(ProcessesExport.read(root.path("processes"), ""));
    }

    private static ExportedViews.UseCase useCase(final JsonNode node) {
        return new ExportedViews.UseCase(text(node, "entry"), text(node, "entryKind"), text(node, "channel"),
            texts(node, "operations"), text(node, "input"), text(node, "kind"),
            list(node, "participants", participant -> new ExportedViews.Participant(text(participant, "type"),
                text(participant, "layer"), text(participant, "part"), text(participant, "reach"))),
            list(node, "aggregates", aggregate -> new ExportedViews.AggregateAccess(text(aggregate, "aggregate"),
                text(aggregate, "access"))),
            list(node, "endpoints", endpoint -> new ExportedViews.Endpoint(text(endpoint, "kind"),
                text(endpoint, "name"), text(endpoint, "detail"), text(endpoint, "access"),
                text(endpoint, "accessSource"))),
            list(node, "openEnds", open -> new ExportedViews.OpenEnd(text(open, "at"), text(open, "reason"))),
            list(node, "continuations", continuation -> new ExportedViews.Continuation(
                text(continuation, "application"), text(continuation, "via"), text(continuation, "certainty"),
                list(continuation, "useCases", started -> text(started, "entry")))),
            list(node, "edges", edge -> new ExportedViews.Edge(text(edge, "from"), text(edge, "to"),
                edge.path("viaInterface").asBoolean(false))),
            list(node, "steps", step -> new ExportedViews.Step(text(step, "from"), text(step, "method"),
                text(step, "to"), text(step, "called"), step.path("line").asInt(0))));
    }

    private static ExportedType type(final JsonNode node) {
        final JsonNode placement = node.path("placement");
        final JsonNode layer = placement.path("layer");
        return new ExportedType(text(node, "name"), text(node, "kind"), list(node, "roles",
            ModelExportReaderAdapter::role), text(layer, "name"), text(layer, "abbreviation"),
            text(placement, "module"), fields(node.path("fields")));
    }

    private static Map<String, String> fields(final JsonNode node) {
        final Map<String, String> fields = new LinkedHashMap<>();
        node.properties().forEach(entry -> fields.put(entry.getKey(), entry.getValue().asText()));
        return fields;
    }

    private static ExportedRole role(final JsonNode node) {
        final JsonNode source = node.path("source");
        final SortedMap<String, String> details = new TreeMap<>();
        node.path("details").properties().forEach(entry -> details.put(entry.getKey(), value(entry.getValue())));
        return new ExportedRole(text(node, "family"), text(node, "role"), text(source, "kind"), text(source, "ref"),
            source.path("priority").asInt(0), details, list(node, "overruled", overruled -> text(overruled,
                "role")));
    }

    private static String value(final JsonNode value) {
        if (value.isArray()) {
            final List<String> items = new ArrayList<>();
            value.forEach(item -> items.add(item.asText()));
            return String.join(", ", items);
        }
        return value.asText();
    }

    private static ExportedRelation relation(final JsonNode node) {
        return new ExportedRelation(text(node, "from"), text(node, "to"), text(node, "kind"), text(node, "label"),
            text(node, "cardinality"));
    }

    private static ExportedFinding finding(final JsonNode node) {
        return new ExportedFinding(text(node, "category"), text(node, "code"), text(node, "severity"),
            text(node, "type"), text(node, "message"));
    }

    private static ExportedEdges edges(final JsonNode node) {
        final JsonNode persistence = node.path("persistence");
        return new ExportedEdges(
            list(node, "inbound", adapter -> new Inbound(text(adapter, "type"),
                list(adapter, "apis", ModelExportReaderAdapter::anInterface), texts(adapter, "services"))),
            list(node, "outbound", adapter -> new Outbound(text(adapter, "type"), texts(adapter, "ports"),
                list(adapter, "clients", ModelExportReaderAdapter::anInterface),
                list(adapter, "repositories", repository -> text(repository, "type")))),
            list(persistence, "entities", entity -> new ExportedEdges.PersistenceType(text(entity, "type"),
                text(entity, "table"))),
            list(persistence, "foreignKeys", key -> new ExportedEdges.ForeignKey(text(key, "name"),
                text(key, "baseTable"), text(key, "baseColumns"), text(key, "referencedTable"),
                text(key, "referencedColumns"))),
            list(node, "mappings", mapping -> new ExportedEdges.Mapping(text(mapping, "mapper"),
                text(mapping, "source"), text(mapping, "target"))));
    }

    private static Interface anInterface(final JsonNode node) {
        return new Interface(text(node, "type"), list(node, "operations", operation -> {
            final JsonNode http = operation.path("http");
            return new ExportedOperation(text(operation, "name"), text(http, "method"), text(http, "path"));
        }));
    }
}
