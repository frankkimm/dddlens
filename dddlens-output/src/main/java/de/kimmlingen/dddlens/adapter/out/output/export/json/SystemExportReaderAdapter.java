package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.databind.JsonNode;
import de.kimmlingen.dddlens.application.comparison.port.out.SystemExportReaderPort;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.Channel;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.ConceptLink;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.ContextLink;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.InterfaceLink;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.Participant;
import de.kimmlingen.dddlens.domain.system.ContractChannelDrawing;

import static de.kimmlingen.dddlens.adapter.out.output.export.json.JsonTree.list;
import static de.kimmlingen.dddlens.adapter.out.output.export.json.JsonTree.text;
import static de.kimmlingen.dddlens.adapter.out.output.export.json.JsonTree.texts;

/**
 * Reads the export of a system overview ({@code system.json}) as written by {@link SystemExportAdapter}; unknown fields
 * are ignored.
 */
public class SystemExportReaderAdapter implements SystemExportReaderPort {

    /**
     * Creates the adapter.
     */
    public SystemExportReaderAdapter() {
        // stateless
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ExportedSystem read(final String json, final String label) {
        final JsonNode root = JsonTree.parse(json, label, SystemExportAdapter.FORMAT_VERSION);
        return new ExportedSystem(label, root.path("formatVersion").asInt(),
            list(root, "participants", SystemExportReaderAdapter::participant),
            list(root, "interfaceRelations", SystemExportReaderAdapter::interfaceRelation),
            list(root, "contextRelations", relation -> new ContextLink(text(relation, "downstream"),
                text(relation, "upstream"), text(relation, "kind"), text(relation, "kindOrigin"))),
            list(root, "conceptualRelations", relation -> new ConceptLink(text(relation, "from"),
                text(relation, "fromPartition"), text(relation, "to"), String.join(", ", texts(relation,
                    "concepts")))),
            list(root, "frontends", FrontendJson::read), channels(root),
            list(root, "contractChannels", channel -> text(channel, "specification") + "#" + text(channel, "name")),
            list(root, "contractChannels", SystemExportReaderAdapter::contractChannel),
            list(root, "channelRelations", relation -> new ExportedSystem.ChannelLink(text(relation, "from"),
                text(relation, "to"), text(relation, "channel"), text(relation, "technology"),
                text(relation, "contractChannel"), text(relation, "subscription"), text(relation, "basis"))),
            list(root, "findings", finding -> new ExportedSystem.Finding(text(finding, "severity"),
                text(finding, "category"), text(finding, "participant"), text(finding, "subject"),
                text(finding, "message"))));
    }

    /** A channel of a contract with its messages, the payload schema where it differs, and its operations. */
    private static ExportedSystem.ContractChannelDetail contractChannel(final JsonNode node) {
        return new ExportedSystem.ContractChannelDetail(text(node, "specification"), text(node, "name"),
            text(node, "title"), text(node, "description"), text(node, "address"),
            list(node, "messages", message -> {
                final String name = text(message, "name");
                final String payload = text(message, "payloadSchema");
                return payload == null || payload.equals(name) ? name : name + " (" + payload + ")";
            }),
            list(node, "operations", operation -> text(operation, "name") + ": " + text(operation, "direction")),
            node.has("drawing") ? drawing(node, node.path("drawing")) : null);
    }

    /** What the drawing of a contract channel shows, as the export wrote it. */
    private static ContractChannelDrawing drawing(final JsonNode channel, final JsonNode drawing) {
        return new ContractChannelDrawing(text(channel, "specification"), text(channel, "name"),
            text(channel, "title"), text(channel, "address"),
            list(channel, "messages", message -> text(message, "name")),
            list(drawing, "senders", SystemExportReaderAdapter::end),
            list(drawing, "receivers", SystemExportReaderAdapter::end),
            list(drawing, "steps", step -> new ContractChannelDrawing.Step(text(step, "application"),
                text(step, "from"), text(step, "table"), text(step, "to"))));
    }

    private static ContractChannelDrawing.End end(final JsonNode end) {
        return new ContractChannelDrawing.End(text(end, "participant"), end.path("external").asBoolean(false),
            text(end, "adapter"), texts(end, "details"));
    }

    /** The named channels of the applications, with the contract channels to choose from where one is missing. */
    private static java.util.List<Channel> channels(final JsonNode root) {
        final java.util.Map<String, java.util.List<String>> choices = new java.util.HashMap<>();
        root.path("channelChoices").forEach(choice -> choices.put(text(choice, "application") + "\n"
            + text(choice, "channel"), texts(choice, "candidates")));
        final java.util.List<Channel> result = new java.util.ArrayList<>();
        for (final JsonNode participant : root.path("participants")) {
            final String application = text(participant, "name");
            for (final JsonNode channel : participant.path("channels")) {
                final String name = text(channel, "name");
                if (name == null) {
                    continue;
                }
                final java.util.Map<String, String> values = new java.util.LinkedHashMap<>();
                channel.path("values").fields().forEachRemaining(entry -> values.put(entry.getKey(),
                    entry.getValue().asText()));
                final JsonNode destination = channel.path("destination");
                final java.util.List<String> distribution = new java.util.ArrayList<>();
                destination.path("distribution").fields().forEachRemaining(entry -> distribution.add(
                    (entry.getKey().isEmpty() ? "" : entry.getKey() + ": ") + entry.getValue().asText()));
                final java.util.List<String> subscriptions = new java.util.ArrayList<>();
                if (text(destination, "subscription") != null) {
                    subscriptions.add(text(destination, "subscription"));
                }
                subscriptions.addAll(texts(destination, "subscriptions"));
                result.add(new Channel(application, name, text(channel, "technology"), text(channel, "direction"),
                    text(channel, "adapter"), text(channel, "configKey"), values, texts(channel, "messageTypes"),
                    text(channel, "specification"), text(channel, "contractChannel"), text(channel, "basis"),
                    choices.getOrDefault(application + "\n" + name, java.util.List.of()), distribution,
                    subscriptions));
            }
        }
        return result;
    }

    private static Participant participant(final JsonNode node) {
        final String type = text(node, "type");
        return new Participant(text(node, "name"), type, "external".equals(type) ? text(node, "kind")
            : text(node, "status"));
    }

    private static InterfaceLink interfaceRelation(final JsonNode node) {
        final JsonNode from = node.path("from");
        final JsonNode to = node.path("to");
        return new InterfaceLink(text(from, "participant"), text(to, "participant"), text(to, "interface"),
            text(from, "client"), text(node.path("source"), "type"));
    }
}
