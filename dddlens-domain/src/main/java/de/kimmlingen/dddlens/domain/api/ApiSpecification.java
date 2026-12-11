package de.kimmlingen.dddlens.domain.api;

import de.kimmlingen.dddlens.domain.finding.Finding;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A specification of an interface: its HTTP operations, its message channels and the operations on them. One
 * specification may describe both.
 *
 * @param name              name of the specification, e.g. its title or file name
 * @param source            where it was read from: a file, an artifact or an address
 * @param operations        its HTTP operations
 * @param channels          its message channels, sorted by name
 * @param messageOperations its operations on the channels
 * @param findings          what reading the description found, e.g. references that cannot be followed
 */
public record ApiSpecification(String name, String source, List<ApiOperation> operations,
        List<ContractChannel> channels, List<MessageOperation> messageOperations, List<Finding> findings) {

    /**
     * Copies the lists.
     *
     * @param name              not {@code null}
     * @param source            not {@code null}
     * @param operations        {@code null} becomes empty
     * @param channels          {@code null} becomes empty; names are unique
     * @param messageOperations {@code null} becomes empty
     * @param findings          {@code null} becomes empty
     */
    public ApiSpecification {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(source, "source");
        operations = operations == null ? List.of() : List.copyOf(operations);
        channels = channels == null ? List.of() : channels.stream().sorted().toList();
        messageOperations = messageOperations == null ? List.of() : List.copyOf(messageOperations);
        findings = findings == null ? List.of() : List.copyOf(findings);
        if (channels.stream().map(ContractChannel::name).distinct().count() != channels.size()) {
            throw new IllegalArgumentException("a channel is described more than once in " + name);
        }
    }

    /**
     * Creates a specification without findings.
     *
     * @param name              not {@code null}
     * @param source            not {@code null}
     * @param operations        {@code null} becomes empty
     * @param channels          {@code null} becomes empty; names are unique
     * @param messageOperations {@code null} becomes empty
     */
    public ApiSpecification(final String name, final String source, final List<ApiOperation> operations,
            final List<ContractChannel> channels, final List<MessageOperation> messageOperations) {
        this(name, source, operations, channels, messageOperations, null);
    }

    /**
     * Creates a specification of HTTP operations only.
     *
     * @param name       not {@code null}
     * @param source     not {@code null}
     * @param operations {@code null} becomes empty
     */
    public ApiSpecification(final String name, final String source, final List<ApiOperation> operations) {
        this(name, source, operations, null, null);
    }

    /**
     * Finds a channel by its name in the specification.
     *
     * @param channelName the name
     * @return the channel, if described
     */
    public Optional<ContractChannel> channel(final String channelName) {
        return channels.stream().filter(channel -> channel.name().equals(channelName)).findFirst();
    }

    /**
     * Returns the messages of all channels, each once.
     *
     * @return the messages in order of the channels
     */
    public List<ContractMessage> messages() {
        return channels.stream().flatMap(channel -> channel.messages().stream()).distinct().toList();
    }
}
