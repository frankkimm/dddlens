package de.kimmlingen.dddlens.adapter.out.api.asyncapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import de.kimmlingen.dddlens.adapter.out.api.ref.ReferenceResolver;
import de.kimmlingen.dddlens.adapter.out.api.ref.ReferenceResolver.Target;
import de.kimmlingen.dddlens.domain.api.AddressTemplate;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.api.ContractChannel;
import de.kimmlingen.dddlens.domain.api.ContractMessage;
import de.kimmlingen.dddlens.domain.api.MessageOperation;
import de.kimmlingen.dddlens.domain.api.MessageOperation.Direction;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.spi.ApiDescriptionExtension;
import de.kimmlingen.dddlens.spi.Extension;
import de.kimmlingen.dddlens.spi.ExtensionKind;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Reads AsyncAPI descriptions, YAML or JSON, bundled or with {@code $ref} to further files: their channels with
 * address, title, description and messages, the operations on them and, per message, the names of the schemas of
 * payload and headers. Version 3 is read as written; version 2 (from 2.0) is mapped onto the same model, where
 * {@code publish} means the described application receives and {@code subscribe} that it sends. Version 1 and
 * unknown versions give a finding and no channels.
 */
public final class AsyncApiExtension implements ApiDescriptionExtension {

    /** Identifier of the extension. */
    public static final String ID = "api-asyncapi";

    private final ObjectMapper mapper = new ObjectMapper(new YAMLFactory());

    /**
     * {@inheritDoc}.
     */
    @Override
    public Extension describe() {
        return Extension.builtIn(ID, ExtensionKind.API_DESCRIPTION);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<ApiSpecification> read(final String name, final String source, final String text) {
        return read(name, source, text, References.NONE);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<ApiSpecification> read(final String name, final String source, final String text,
            final References references) {
        final JsonNode root;
        try {
            // YAML is a superset of JSON, so one parser reads both
            root = mapper.readTree(text);
        } catch (final IOException e) {
            return Optional.empty();
        }
        if (root == null || !root.isObject() || !root.path("asyncapi").isValueNode()) {
            return Optional.empty();
        }
        final String title = root.path("info").path("title").asText("");
        final String specification = title.isBlank() ? name : title.strip();
        final String version = root.path("asyncapi").asText("").strip();
        final ReferenceResolver resolver = new ReferenceResolver(mapper, source, root, references);
        final Reading reading = new Reading(resolver);
        if (version.startsWith("3.")) {
            reading.version3();
        } else if (version.startsWith("2.")) {
            reading.version2();
        } else {
            return Optional.of(new ApiSpecification(specification, source, null, null, null,
                List.of(Finding.of(FindingCategory.ASYNCAPI_VERSION_UNSUPPORTED, null, source, version))));
        }
        return Optional.of(new ApiSpecification(specification, source, null, reading.channels(), reading.operations,
            resolver.findings()));
    }

    /** Reads one description. */
    private static final class Reading {

        private final ReferenceResolver resolver;
        private final Map<String, ChannelParts> channels = new LinkedHashMap<>();
        private final List<MessageOperation> operations = new ArrayList<>();

        Reading(final ReferenceResolver resolver) {
            this.resolver = resolver;
        }

        List<ContractChannel> channels() {
            return channels.entrySet().stream().map(entry -> new ContractChannel(entry.getKey(),
                entry.getValue().address == null ? null : AddressTemplate.of(entry.getValue().address),
                entry.getValue().title, entry.getValue().description,
                List.copyOf(entry.getValue().messages.values()))).toList();
        }

        /** Version 3: channels and operations are separate; operations refer to channels and their messages. */
        void version3() {
            final Target root = resolver.root();
            for (final Map.Entry<String, Target> entry : entries(root, "channels")) {
                resolver.follow(entry.getValue()).ifPresent(channel -> {
                    final ChannelParts parts = new ChannelParts(channel.text("address"), channel.text("title"),
                        channel.text("description"));
                    for (final Map.Entry<String, Target> message : entries(channel, "messages")) {
                        message(message.getKey(), message.getValue())
                            .ifPresent(read -> parts.messages.put(message.getKey(), read));
                    }
                    channels.put(entry.getKey(), parts);
                });
            }
            for (final Map.Entry<String, Target> entry : entries(root, "operations")) {
                resolver.follow(entry.getValue()).ifPresent(operation -> {
                    final Direction direction = switch (String.valueOf(operation.lowerText("action"))) {
                        case "send" -> Direction.SEND;
                        case "receive" -> Direction.RECEIVE;
                        default -> null;
                    };
                    final String channel = channelName(resolver.in(operation, operation.node().path("channel")));
                    if (direction == null || channel == null) {
                        return;
                    }
                    final List<String> messages = new ArrayList<>();
                    for (final JsonNode reference : operation.node().path("messages")) {
                        final Target message = resolver.in(operation, reference);
                        final String key = new Target(reference, null, null,
                            reference.path("$ref").asText(null)).referenceName();
                        resolver.follow(message).map(read -> messageName(key, read)).filter(name -> name != null)
                            .ifPresent(messages::add);
                    }
                    operations.add(new MessageOperation(entry.getKey(), direction, channel, messages));
                });
            }
        }

        /**
         * Version 2: the channels are named by their address and hold the operations; {@code publish} is what others
         * send to the described application, {@code subscribe} what it sends.
         */
        void version2() {
            for (final Map.Entry<String, Target> entry : entries(resolver.root(), "channels")) {
                resolver.follow(entry.getValue()).ifPresent(channel -> {
                    final ChannelParts parts = new ChannelParts(entry.getKey(), null, channel.text("description"));
                    channels.put(entry.getKey(), parts);
                    operation2(entry.getKey(), channel, "publish", Direction.RECEIVE, parts);
                    operation2(entry.getKey(), channel, "subscribe", Direction.SEND, parts);
                });
            }
        }

        private void operation2(final String channel, final Target item, final String verb,
                final Direction direction, final ChannelParts parts) {
            if (!item.has(verb)) {
                return;
            }
            resolver.follow(resolver.in(item, item.node().get(verb))).ifPresent(operation -> {
                final String name = operation.text("operationId") == null ? verb + " " + channel
                    : operation.text("operationId");
                final List<String> messages = new ArrayList<>();
                if (operation.has("message")) {
                    resolver.follow(resolver.in(operation, operation.node().get("message"))).ifPresent(message -> {
                        final List<Target> each = new ArrayList<>();
                        if (message.has("oneOf")) {
                            message.node().get("oneOf").forEach(one -> each.add(resolver.in(message, one)));
                        } else {
                            each.add(message);
                        }
                        for (final Target one : each) {
                            final String key = keyOf(one);
                            message(key == null ? name : key, one).ifPresent(read -> {
                                parts.messages.putIfAbsent(read.name(), read);
                                messages.add(read.name());
                            });
                        }
                    });
                }
                operations.add(new MessageOperation(name, direction, channel, messages));
            });
        }

        /** The name a reference to a message gives, before it is followed; {@code null} for an inline message. */
        private static String keyOf(final Target message) {
            if (message.node().path("$ref").isTextual()) {
                return new Target(message.node(), null, null, message.node().get("$ref").asText()).referenceName();
            }
            return message.reference() == null ? null : message.referenceName();
        }

        private Optional<ContractMessage> message(final String key, final Target start) {
            return resolver.follow(start).flatMap(message -> {
                final String name = messageName(key, message);
                if (name == null) {
                    return Optional.empty();
                }
                return Optional.of(new ContractMessage(name, message.text("title"), schemaName(message, "payload"),
                    schemaName(message, "headers")));
            });
        }

        private static String messageName(final String key, final Target message) {
            if (message.text("name") != null) {
                return message.text("name");
            }
            if (message.text("messageId") != null) {
                return message.text("messageId");
            }
            return key;
        }

        /**
         * Names the schema of the payload or the headers: by the reference to it, otherwise by its title.
         */
        private String schemaName(final Target message, final String property) {
            if (!message.has(property)) {
                return null;
            }
            Target schema = resolver.in(message, message.node().get(property));
            // version 3 allows a schema with its format: {schemaFormat, schema}
            if (schema.has("schemaFormat") && schema.has("schema")) {
                schema = resolver.in(schema, schema.node().get("schema"));
            }
            return resolver.follow(schema).map(read -> read.reference() == null ? read.text("title")
                : read.referenceName()).orElse(null);
        }

        /** The name of the channel an operation refers to: the last part of the reference. */
        private String channelName(final Target channel) {
            if (!channel.node().path("$ref").isTextual()) {
                return null;
            }
            final String name = new Target(channel.node(), null, null, channel.node().get("$ref").asText())
                .referenceName();
            if (name == null || !channels.containsKey(name)) {
                return resolver.follow(channel).map(read -> name).orElse(null);
            }
            return name;
        }

        private List<Map.Entry<String, Target>> entries(final Target within, final String property) {
            final List<Map.Entry<String, Target>> result = new ArrayList<>();
            final JsonNode object = within.node().path(property);
            if (!object.isObject()) {
                return result;
            }
            final Iterator<Map.Entry<String, JsonNode>> fields = object.fields();
            while (fields.hasNext()) {
                final Map.Entry<String, JsonNode> field = fields.next();
                result.add(Map.entry(field.getKey(), resolver.in(within, field.getValue())));
            }
            return result;
        }
    }

    /** What is read of a channel before its messages are complete. */
    private static final class ChannelParts {

        private final String address;
        private final String title;
        private final String description;
        private final Map<String, ContractMessage> messages = new LinkedHashMap<>();

        ChannelParts(final String address, final String title, final String description) {
            this.address = address;
            this.title = title;
            this.description = description;
        }
    }
}
