package de.kimmlingen.dddlens.adapter.out.json;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.util.DefaultIndenter;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.core.util.Separators;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.port.out.SystemExportPort;
import de.kimmlingen.dddlens.domain.adapter.DatabaseUse.Access;
import de.kimmlingen.dddlens.domain.adapter.InterfaceKind;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.context.BoundedContext;
import de.kimmlingen.dddlens.domain.context.Classification;
import de.kimmlingen.dddlens.domain.context.InternalPartitionRelation;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.ConceptualRelation;
import de.kimmlingen.dddlens.domain.system.ContextRelation;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.Declared;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.Derived;
import de.kimmlingen.dddlens.domain.system.KindSuggestion;
import de.kimmlingen.dddlens.domain.system.OfferedInterface;
import de.kimmlingen.dddlens.domain.system.SystemFinding;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import de.kimmlingen.dddlens.domain.system.SystemParticipant;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ApplicationParticipant;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ExternalParticipant;
import de.kimmlingen.dddlens.domain.system.SystemSettings;
import de.kimmlingen.dddlens.domain.system.UsedInterface;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Exports the system overview as JSON document {@code system.json}: participants with their interfaces, connections
 * with their source, relationships with kind and origin, and findings. The output is deterministic: fixed order, no
 * time stamps, no paths. Fields without value are left out.
 */
public class SystemExportAdapter implements SystemExportPort {

    /** Version of the format; it rises only with incompatible changes. */
    public static final int FORMAT_VERSION = 1;

    /** File name of the export. */
    public static final String FILE_NAME = "system.json";

    private static final String LINE_FEED = "\n";

    private final ObjectWriter writer;

    /**
     * Creates the adapter.
     */
    public SystemExportAdapter() {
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
    public Path write(final SystemModel system, final SystemSettings settings) {
        final Map<String, Object> document = new LinkedHashMap<>();
        document.put("formatVersion", FORMAT_VERSION);
        document.put("participants", system.participants().stream().map(SystemExportAdapter::participant).toList());
        document.put("interfaceRelations", system.interfaceRelations().stream()
            .map(SystemExportAdapter::interfaceRelation).toList());
        if (!system.channelRelations().isEmpty()) {
            document.put("channelRelations", system.channelRelations().stream().map(relation -> {
                final Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("from", relation.from());
                entry.put("to", relation.to());
                entry.put("channel", relation.channel());
                entry.put("technology", relation.technology().label());
                return entry;
            }).toList());
        }
        document.put("contextRelations", system.contextRelations().stream().map(SystemExportAdapter::contextRelation)
            .toList());
        document.put("findings", system.findings().stream().map(SystemExportAdapter::finding).toList());
        if (!system.conceptualRelations().isEmpty()) {
            document.put("conceptualRelations", system.conceptualRelations().stream()
                .map(SystemExportAdapter::conceptual).toList());
        }
        final Path file = settings.output().resolve(FILE_NAME);
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, writer.writeValueAsString(document) + LINE_FEED, StandardCharsets.UTF_8);
            return file;
        } catch (final JsonProcessingException e) {
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "Cannot export the system", e);
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "Cannot write " + file, e);
        }
    }

    private static Map<String, Object> participant(final SystemParticipant participant) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("name", participant.name());
        if (participant instanceof ApplicationParticipant application) {
            result.put("type", "application");
            result.put("status", application.analysed() ? "analysed" : "not-analysed");
            put(result, "failure", application.failure());
            classification(result, application.classification());
            result.put("boundedContexts", application.boundedContexts().stream().map(SystemExportAdapter::context)
                .toList());
            if (!application.contextRelations().isEmpty()) {
                result.put("contextRelations", application.contextRelations().stream()
                    .map(SystemExportAdapter::innerRelation).toList());
            }
            result.put("offered", application.offered().stream().map(SystemExportAdapter::offered).toList());
            result.put("clients", application.clients().stream().map(SystemExportAdapter::client).toList());
            if (!application.channels().isEmpty()) {
                result.put("channels", application.channels().stream().map(SystemExportAdapter::channel).toList());
            }
            if (application.database() != null) {
                final Map<String, Object> database = new LinkedHashMap<>();
                application.databaseName().ifPresent(name -> database.put("name", name));
                database.put("access", application.database().access().stream().map(Access::label).toList());
                database.put("evidence", application.database().evidence().stream().map(TypeRef::qualifiedName)
                    .toList());
                result.put("database", database);
            }
        } else if (participant instanceof ExternalParticipant external) {
            result.put("type", "external");
            result.put("kind", external.system().kind().fileName());
            put(result, "description", external.system().description());
            classification(result, external.system().classification());
            if (external.system().planned()) {
                result.put("status", external.system().status().fileName());
            }
        }
        return result;
    }

    private static Map<String, Object> innerRelation(final InternalPartitionRelation relation) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("downstream", relation.downstream());
        result.put("upstream", relation.upstream());
        if (relation.kind() != null) {
            result.put("kind", relation.kind().fileName());
        }
        result.put("declared", relation.declared());
        result.put("evidence", relation.evidence().size());
        return result;
    }

    private static Map<String, Object> conceptual(final ConceptualRelation relation) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("from", relation.from());
        if (relation.fromPartition() != null) {
            result.put("fromPartition", relation.fromPartition());
        }
        result.put("to", relation.to());
        result.put("concepts", relation.concepts().stream().map(TypeRef::qualifiedName).toList());
        result.put("usedBy", relation.usedBy().stream().map(TypeRef::qualifiedName).toList());
        return result;
    }

    private static Map<String, Object> context(final BoundedContext context) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("name", context.name());
        result.put("kind", context.sharedKernel() ? "SHARED_KERNEL" : "REGULAR");
        classification(result, context.classification());
        if (context.implicit()) {
            result.put("implicit", true);
        }
        return result;
    }

    private static void classification(final Map<String, Object> target, final Classification classification) {
        if (classification != null) {
            target.put("classification", classification.fileName());
        }
    }

    private static Map<String, Object> offered(final OfferedInterface offered) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("interface", offered.type().qualifiedName());
        result.put("adapter", offered.adapter().qualifiedName());
        if (offered.kind() != InterfaceKind.JAVA_API) {
            result.put("kind", offered.kind().label());
        }
        result.put("operations", operations(offered.operations()));
        return result;
    }

    private static Map<String, Object> channel(final MessageChannel channel) {
        final Map<String, Object> result = new LinkedHashMap<>();
        put(result, "name", channel.name());
        result.put("technology", channel.technology().label());
        result.put("direction", channel.flow().label());
        result.put("adapter", channel.type().qualifiedName());
        put(result, "method", channel.method());
        return result;
    }

    private static Map<String, Object> client(final UsedInterface client) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("client", client.client().qualifiedName());
        result.put("adapter", client.adapter().qualifiedName());
        put(result, "name", client.name());
        put(result, "target", client.target());
        result.put("operations", operations(client.operations()));
        result.put("models", client.models().stream().map(model -> model.qualifiedName()).toList());
        return result;
    }

    private static List<Map<String, Object>> operations(final List<Operation> operations) {
        return operations.stream().map(operation -> {
            final Map<String, Object> result = new LinkedHashMap<>();
            result.put("name", operation.name());
            operation.endpoint().ifPresent(endpoint -> {
                final Map<String, Object> http = new LinkedHashMap<>();
                http.put("method", endpoint.method());
                http.put("path", endpoint.path());
                if (endpoint.page()) {
                    http.put("page", true);
                }
                result.put("http", http);
            });
            return result;
        }).toList();
    }

    private static Map<String, Object> interfaceRelation(final InterfaceRelation relation) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("from", end(relation.from(), "client"));
        result.put("to", end(relation.to(), "interface"));
        final Map<String, Object> source = new LinkedHashMap<>();
        if (relation.source() instanceof Derived derived) {
            source.put("type", "derived");
            source.put("matches", derived.matches().stream().map(match -> {
                final Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("method", match.method());
                entry.put("path", match.path());
                entry.put("clientOperation", match.clientOperation());
                entry.put("offeredOperation", match.offeredOperation());
                return entry;
            }).toList());
        } else if (relation.source() instanceof Declared declared) {
            source.put("type", "declared");
            if (declared.location() != null) {
                source.put("line", declared.location().line());
                source.put("column", declared.location().column());
            }
        }
        result.put("source", source);
        return result;
    }

    private static Map<String, Object> end(final InterfaceRelation.End end, final String typeKey) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("participant", end.participant());
        if (end.type() != null) {
            result.put(typeKey, end.type().qualifiedName());
        }
        if (end.context() != null) {
            result.put("context", end.context());
        }
        return result;
    }

    private static Map<String, Object> contextRelation(final ContextRelation relation) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("downstream", relation.downstream());
        result.put("upstream", relation.upstream());
        if (relation.kind() != null) {
            result.put("kind", relation.kind().fileName());
        }
        result.put("kindOrigin", relation.origin().name().toLowerCase(Locale.ROOT));
        result.put("evidence", relation.evidence());
        result.put("overridden", relation.overridden().stream().map(SystemExportAdapter::suggestion).toList());
        return result;
    }

    private static Map<String, Object> suggestion(final KindSuggestion suggestion) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("kind", suggestion.kind().fileName());
        result.put("rule", suggestion.rule());
        result.put("evidence", suggestion.evidence());
        return result;
    }

    private static Map<String, Object> finding(final SystemFinding finding) {
        final Map<String, Object> result = new LinkedHashMap<>();
        result.put("severity", finding.severity().name().toLowerCase(Locale.ROOT));
        result.put("category", finding.category().label());
        result.put("participant", finding.participant());
        result.put("subject", finding.subject());
        result.put("message", finding.message());
        return result;
    }

    private static void put(final Map<String, Object> target, final String key, final String value) {
        if (value != null) {
            target.put(key, value);
        }
    }
}
