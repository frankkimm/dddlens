package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.util.DefaultIndenter;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.core.util.Separators;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.workspace.port.out.SystemExportPort;
import de.kimmlingen.dddlens.domain.adapter.DatabaseUse.Access;
import de.kimmlingen.dddlens.domain.adapter.InterfaceKind;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.api.ApiEndpoint;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.api.ContractChannel;
import de.kimmlingen.dddlens.domain.context.BoundedContext;
import de.kimmlingen.dddlens.domain.context.Classification;
import de.kimmlingen.dddlens.domain.context.InternalPartitionRelation;
import de.kimmlingen.dddlens.domain.frontend.AnalysedFrontend;
import de.kimmlingen.dddlens.domain.frontend.ApiCall;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.ConceptualRelation;
import de.kimmlingen.dddlens.domain.system.ContextRelation;
import de.kimmlingen.dddlens.domain.system.ContractChannelDrawing;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.Declared;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.Derived;
import de.kimmlingen.dddlens.domain.system.KindSuggestion;
import de.kimmlingen.dddlens.domain.system.MemberRef;
import de.kimmlingen.dddlens.domain.system.OfferedInterface;
import de.kimmlingen.dddlens.domain.system.ProcessLink;
import de.kimmlingen.dddlens.domain.system.SystemFinding;
import de.kimmlingen.dddlens.domain.system.SystemContracts;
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
        // additive: only systems whose boxes belong to systems carry these keys
        if (!system.groups().isEmpty()) {
            document.put("systems", system.groups().systems().stream().map(member -> {
                final Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("name", member.system());
                entry.put("title", member.title());
                entry.put("origin", member.origin().name().toLowerCase(java.util.Locale.ROOT));
                entry.put("color", member.color().hex());
                return entry;
            }).toList());
        }
        document.put("participants", system.participants().stream().map(participant -> {
            final Map<String, Object> entry = participant(participant, system.contracts());
            system.groups().ofBox(participant.name(), participant instanceof ExternalParticipant)
                .ifPresent(member -> entry.put("system", member.system()));
            return entry;
        }).toList());
        // additive: only systems whose applications list contracts carry these keys
        if (!system.contracts().isEmpty()) {
            document.put("contractChannels", contractChannels(system.contracts(), ContractChannelDrawing.of(system)));
            if (!system.contracts().choices().isEmpty()) {
                document.put("channelChoices", system.contracts().choices().stream().map(choice -> {
                    final Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put("application", choice.application());
                    entry.put("channel", choice.channel());
                    entry.put("candidates", choice.candidates());
                    return entry;
                }).toList());
            }
        }
        // additive: only systems with specifications of HTTP operations carry this key
        if (!system.apiContracts().isEmpty()) {
            document.put("apiContracts", system.apiContracts().stream().map(ApiContractJson::write).toList());
        }
        document.put("interfaceRelations", system.interfaceRelations().stream()
            .map(SystemExportAdapter::interfaceRelation).toList());
        if (!system.processLinks().isEmpty()) {
            document.put("processLinks", system.processLinks().stream().map(SystemExportAdapter::processLink)
                .toList());
        }
        if (!system.channelRelations().isEmpty()) {
            document.put("channelRelations", system.channelRelations().stream().map(relation -> {
                final Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("from", relation.from());
                entry.put("to", relation.to());
                entry.put("channel", relation.channel());
                entry.put("technology", relation.technology().label());
                // additive: contract channel and subscription only where known, the basis always
                if (relation.contractChannel() != null) {
                    entry.put("contractChannel", relation.contractChannel());
                }
                if (relation.subscription() != null) {
                    entry.put("subscription", relation.subscription());
                }
                entry.put("basis", relation.basis().label());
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
        if (!system.frontends().isEmpty()) {
            document.put("operations", system.frontends().stream().map(SystemExportAdapter::operations).toList());
            document.put("frontends", system.frontends().stream().map(frontend -> {
                final Map<String, Object> entry = new LinkedHashMap<>(FrontendJson.write(frontend));
                system.groups().of(MemberRef.frontend(frontend.name())).ifPresent(member -> entry.put("system",
                    member.system()));
                return entry;
            }).toList());
        }
        if (!system.deployment().isEmpty()) {
            document.put("deployment", DeploymentJson.deployment(system));
        }
        if (!system.catalog().entries().isEmpty()) {
            document.put("catalog", DeploymentJson.catalog(system.catalog()));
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

    /**
     * The channels of the contracts, per description: address, messages, the operations on the channel and the
     * channels of the code assigned to it, and what its drawing shows.
     */
    private static List<Map<String, Object>> contractChannels(final SystemContracts contracts,
            final List<ContractChannelDrawing> drawings) {
        final List<Map<String, Object>> result = new java.util.ArrayList<>();
        for (final ApiSpecification specification : contracts.distinct()) {
            for (final ContractChannel channel : specification.channels()) {
                final Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("specification", specification.name());
                entry.put("source", specification.source());
                entry.put("name", channel.name());
                if (channel.address() != null) {
                    entry.put("address", channel.address().text());
                    if (channel.address().templated()) {
                        entry.put("parameters", channel.address().parameters());
                    }
                }
                put(entry, "title", channel.title());
                put(entry, "description", channel.description());
                entry.put("messages", channel.messages().stream().map(message -> {
                    final Map<String, Object> item = new LinkedHashMap<>();
                    item.put("name", message.name());
                    put(item, "title", message.title());
                    put(item, "payloadSchema", message.payloadSchema());
                    put(item, "headerSchema", message.headerSchema());
                    return item;
                }).toList());
                entry.put("operations", specification.messageOperations().stream()
                    .filter(operation -> operation.channel().equals(channel.name())).map(operation -> {
                        final Map<String, Object> item = new LinkedHashMap<>();
                        item.put("name", operation.name());
                        item.put("direction", operation.direction().name().toLowerCase(Locale.ROOT));
                        if (!operation.messages().isEmpty()) {
                            item.put("messages", operation.messages());
                        }
                        return item;
                    }).toList());
                entry.put("assigned", contracts.assignments().stream()
                    .filter(assignment -> assignment.specification().equals(specification.name())
                        && assignment.contractChannel().equals(channel.name())).map(assignment -> {
                            final Map<String, Object> item = new LinkedHashMap<>();
                            item.put("application", assignment.application());
                            item.put("channel", assignment.channel());
                            item.put("basis", assignment.basis().label());
                            return item;
                        }).toList());
                drawings.stream().filter(drawing -> drawing.key().equals(specification.name() + "#" + channel.name()))
                    .findFirst().ifPresent(drawing -> entry.put("drawing", drawing(drawing)));
                result.add(entry);
            }
        }
        return result;
    }

    /** The operations a frontend uses, with their callers and endpoints, the calls without target and the findings. */
    private static Map<String, Object> operations(final AnalysedFrontend frontend) {
        final Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("frontend", frontend.name());
        if (!frontend.problems().isEmpty()) {
            entry.put("problems", frontend.problems());
        }
        if (frontend.match() == null) {
            return entry;
        }
        entry.put("operations", frontend.match().operations().stream().map(target -> {
            final Map<String, Object> operation = new LinkedHashMap<>();
            operation.put("application", target.application());
            operation.put("specification", target.operation().specification());
            put(operation, "operationId", target.operation().operationId());
            operation.put("method", target.operation().verb());
            operation.put("path", target.operation().path());
            if (target.endpoint() != null) {
                operation.put("endpoint", endpoint(target.endpoint()));
            }
            operation.put("callers", target.callers().stream().map(SystemExportAdapter::caller).toList());
            return operation;
        }).toList());
        final List<Map<String, Object>> open = frontend.match().calls().stream()
            .filter(target -> target.operation() == null).map(target -> caller(target.call())).toList();
        if (!open.isEmpty()) {
            entry.put("callsWithoutOperation", open);
        }
        entry.put("findings", frontend.match().findings().stream().map(finding -> {
            final Map<String, Object> item = new LinkedHashMap<>();
            item.put("kind", finding.kind().name().toLowerCase(Locale.ROOT).replace('_', '-'));
            item.put("element", finding.element());
            item.put("reason", finding.reason());
            return item;
        }).toList());
        return entry;
    }

    private static Map<String, Object> endpoint(final ApiEndpoint endpoint) {
        final Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("adapter", endpoint.adapter());
        entry.put("method", endpoint.method());
        entry.put("path", endpoint.path());
        return entry;
    }

    private static Map<String, Object> caller(final ApiCall call) {
        final Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("owner", call.owner());
        entry.put("member", call.member());
        entry.put("method", call.verb());
        put(entry, "path", call.path());
        put(entry, "unresolved", call.unresolved());
        if (call.source() != null) {
            entry.put("file", call.source().file());
            entry.put("line", call.source().line());
        }
        return entry;
    }

    private static Map<String, Object> participant(final SystemParticipant participant,
            final SystemContracts contracts) {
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
                result.put("channels", application.channels().stream().map(channel -> {
                    final Map<String, Object> entry = channel(channel);
                    if (channel.named()) {
                        contracts.assignment(application.name(), channel.name()).ifPresent(assignment -> {
                            entry.put("specification", assignment.specification());
                            entry.put("contractChannel", assignment.contractChannel());
                            entry.put("basis", assignment.basis().label());
                        });
                    }
                    return entry;
                }).toList());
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
        // additive: only channels named by configuration or with more facts carry these keys
        if (channel.configuration() != null) {
            result.put("source", channel.source().label());
            result.put("configKey", channel.configuration().key());
            if (!channel.configuration().values().isEmpty()) {
                result.put("values", channel.configuration().values());
            }
        }
        if (channel.destination() != null) {
            final Map<String, Object> destination = new LinkedHashMap<>();
            put(destination, "address", channel.destination().address());
            if (!channel.destination().distribution().isEmpty()) {
                final Map<String, String> distribution = new LinkedHashMap<>();
                channel.destination().distribution().forEach((profile, kind) -> distribution.put(profile,
                    kind.label()));
                destination.put("distribution", distribution);
            }
            if (channel.destination().choice() != null) {
                destination.put("distributionKey", channel.destination().choice().setting().key());
            }
            put(destination, "subscription", channel.destination().subscription());
            final java.util.Set<String> named = new java.util.TreeSet<>(channel.subscriptions());
            if (channel.destination().subscription() != null) {
                named.remove(channel.destination().subscription());
            }
            if (!named.isEmpty()) {
                destination.put("subscriptions", List.copyOf(named));
            }
            // a destination that only knows how its technology names queues says nothing yet
            if (!destination.isEmpty()) {
                result.put("destination", destination);
            }
        }
        if (!channel.messageTypes().isEmpty()) {
            result.put("messageTypes", channel.messageTypes().stream().map(type -> type.qualifiedName()).toList());
        }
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
        finding.category().code().ifPresent(code -> result.put("code", code));
        result.put("participant", finding.participant());
        result.put("subject", finding.subject());
        result.put("message", finding.message());
        return result;
    }

    /** What the drawing of a contract channel shows: its ends with adapter and details, and the lines of handovers. */
    private static Map<String, Object> drawing(final ContractChannelDrawing drawing) {
        final Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("senders", drawing.senders().stream().map(SystemExportAdapter::end).toList());
        entry.put("receivers", drawing.receivers().stream().map(SystemExportAdapter::end).toList());
        entry.put("steps", drawing.steps().stream().map(step -> {
            final Map<String, Object> item = new LinkedHashMap<>();
            item.put("application", step.application());
            item.put("from", step.from());
            put(item, "table", step.table());
            item.put("to", step.to());
            return item;
        }).toList());
        return entry;
    }

    private static Map<String, Object> end(final ContractChannelDrawing.End end) {
        final Map<String, Object> item = new LinkedHashMap<>();
        item.put("participant", end.participant());
        if (end.external()) {
            item.put("external", true);
        }
        put(item, "adapter", end.adapter());
        if (!end.details().isEmpty()) {
            item.put("details", end.details());
        }
        return item;
    }

    /** A process of the process map; empty lists are left out. */
    private static Map<String, Object> processLink(final ProcessLink link) {
        final Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("application", link.application());
        entry.put("process", link.process());
        entry.put("name", link.name());
        entry.put("deployed", link.deployed());
        if (!link.performers().isEmpty()) {
            entry.put("performers", link.performers());
        }
        if (!link.reached().isEmpty()) {
            entry.put("reached", link.reached());
        }
        if (!link.calls().isEmpty()) {
            entry.put("calls", link.calls().stream().map(call -> {
                final Map<String, Object> value = new LinkedHashMap<>();
                value.put("element", call.element());
                value.put("process", call.process());
                put(value, "application", call.application());
                put(value, "key", call.key());
                return value;
            }).toList());
        }
        if (!link.messages().isEmpty()) {
            entry.put("messages", link.messages().stream().map(message -> {
                final Map<String, Object> value = new LinkedHashMap<>();
                value.put("message", message.message());
                value.put("application", message.application());
                value.put("process", message.process());
                value.put("basis", message.basis().label());
                return value;
            }).toList());
        }
        if (!link.deliveries().isEmpty()) {
            entry.put("deliveries", link.deliveries().stream().map(delivery -> {
                final Map<String, Object> value = new LinkedHashMap<>();
                value.put("environment", delivery.environment());
                value.put("definition", delivery.definition());
                value.put("chart", delivery.chart());
                value.put("release", delivery.release());
                value.put("namespace", delivery.namespace());
                return value;
            }).toList());
        }
        if (!link.stepCalls().isEmpty()) {
            entry.put("stepCalls", link.stepCalls().stream().map(call -> {
                final Map<String, Object> value = new LinkedHashMap<>();
                value.put("element", call.element());
                value.put("participant", call.participant());
                value.put("kind", call.application() ? "application" : "external");
                value.put(call.channel() ? "channel" : "interface", call.target());
                if (!call.client().isEmpty()) {
                    value.put("client", call.client());
                }
                if (!call.caller().equals(link.application())) {
                    value.put("caller", call.caller());
                }
                return value;
            }).toList());
        }
        return entry;
    }

    private static void put(final Map<String, Object> target, final String key, final String value) {
        if (value != null) {
            target.put(key, value);
        }
    }
}
