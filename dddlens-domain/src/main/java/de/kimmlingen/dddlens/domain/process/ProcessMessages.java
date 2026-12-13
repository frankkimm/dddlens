package de.kimmlingen.dddlens.domain.process;

import de.kimmlingen.dddlens.domain.process.ProcessFacts.ProcessEntry;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Connects the messages of the processes of an application to message channels: by an assignment of the
 * configuration, else by a channel of the application with the same name apart from case and special characters.
 */
public final class ProcessMessages {

    private ProcessMessages() {
    }

    /**
     * An assignment of a message to a channel or a contract channel in the configuration.
     *
     * @param message  name of the message
     * @param channel  name of the channel; {@code null} for a contract channel
     * @param contract key of the contract channel; {@code null} for a channel
     */
    public record Mapping(String message, String channel, String contract) {

        /**
         * Validates the components.
         *
         * @param message  not blank
         * @param channel  channel or {@code null}
         * @param contract contract channel or {@code null}; a blank channel or contract channel becomes {@code null}
         */
        public Mapping {
            if (message == null || message.isBlank()) {
                throw new IllegalArgumentException("a message mapping needs a message");
            }
            channel = channel == null || channel.isBlank() ? null : channel;
            contract = contract == null || contract.isBlank() ? null : contract;
        }
    }

    /**
     * Returns the names of the messages the leading version of a process names, in the order of its elements.
     *
     * @param entry the process
     * @return the names, else the identifiers of the messages
     */
    public static List<String> names(final ProcessEntry entry) {
        final ProcessModel model = entry.leading().model();
        final Set<String> names = new LinkedHashSet<>();
        for (final ProcessElement element : entry.process().elements()) {
            if (element.message() != null) {
                names.add(model.message(element.message()).map(message -> message.name() == null ? message.id()
                    : message.name()).orElse(element.message()));
            }
        }
        return List.copyOf(names);
    }

    /**
     * Connects the messages.
     *
     * @param facts    the processes of the application
     * @param channels names of the channels the application sends to or receives from
     * @param mappings assignments of the configuration
     * @return the connections, per process in the order of its messages
     */
    public static List<MessageLink> link(final ProcessFacts facts, final Collection<String> channels,
            final List<Mapping> mappings) {
        final List<MessageLink> links = new ArrayList<>();
        for (final ProcessEntry entry : facts.entries()) {
            for (final String message : names(entry)) {
                final Optional<Mapping> mapped = mappings == null ? Optional.empty() : mappings.stream()
                    .filter(Objects::nonNull).filter(mapping -> mapping.message().equals(message)
                        && (mapping.channel() != null || mapping.contract() != null)).findFirst();
                if (mapped.isPresent()) {
                    links.add(new MessageLink(entry.key(), message, mapped.get().contract() == null
                        ? mapped.get().channel() : null, mapped.get().contract(), MessageLink.Basis.CONFIGURATION));
                    continue;
                }
                final String normalized = ProcessVersions.normalized(message);
                (channels == null ? List.<String>of() : channels).stream().filter(Objects::nonNull).distinct()
                    .filter(channel -> !normalized.isEmpty() && ProcessVersions.normalized(channel).equals(normalized))
                    .findFirst().ifPresent(channel -> links.add(new MessageLink(entry.key(), message, channel, null,
                        MessageLink.Basis.NAME)));
            }
        }
        return List.copyOf(links);
    }

    /**
     * Returns the names of the messages elements of the leading version wait for: message start, catch and boundary
     * events and receive tasks.
     *
     * @param entry the process
     * @return the names, in the order of the elements
     */
    public static List<String> awaited(final ProcessEntry entry) {
        return named(entry, true);
    }

    /**
     * Returns the names of the messages elements of the leading version throw: message throw and end events and
     * send tasks.
     *
     * @param entry the process
     * @return the names, in the order of the elements
     */
    public static List<String> thrown(final ProcessEntry entry) {
        return named(entry, false);
    }

    private static List<String> named(final ProcessEntry entry, final boolean waiting) {
        final ProcessModel model = entry.leading().model();
        final Set<String> names = new LinkedHashSet<>();
        for (final ProcessElement element : entry.process().elements()) {
            if (element.message() != null && (waiting ? ProcessBinding.waits(element) : throwsMessage(element))) {
                names.add(model.message(element.message()).map(message -> message.name() == null ? message.id()
                    : message.name()).orElse(element.message()));
            }
        }
        return List.copyOf(names);
    }

    private static boolean throwsMessage(final ProcessElement element) {
        return element.kind() == ElementKind.SEND_TASK || element.eventDefinition() == EventDefinition.MESSAGE
            && (element.kind() == ElementKind.INTERMEDIATE_THROW_EVENT || element.kind() == ElementKind.END_EVENT);
    }
}
