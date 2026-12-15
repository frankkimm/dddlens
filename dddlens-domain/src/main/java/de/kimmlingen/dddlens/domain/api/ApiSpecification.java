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
 * @param base              the path of the first server the description names, e.g. {@code /api}, which the paths
 *                          of its operations start with; empty without one
 * @param version           the version the description gives itself, e.g. {@code info.version} of an OpenAPI
 *                          description; empty without one
 */
public record ApiSpecification(String name, String source, List<ApiOperation> operations,
        List<ContractChannel> channels, List<MessageOperation> messageOperations, List<Finding> findings,
        String base, String version) {

    /**
     * Copies the lists.
     *
     * @param name              not {@code null}
     * @param source            not {@code null}
     * @param operations        {@code null} becomes empty
     * @param channels          {@code null} becomes empty; names are unique
     * @param messageOperations {@code null} becomes empty
     * @param findings          {@code null} becomes empty
     * @param base              {@code null}, blank and {@code /} become empty; a trailing slash is dropped
     * @param version           {@code null} and blank become empty
     */
    public ApiSpecification {
        base = base == null || base.isBlank() || "/".equals(base.strip()) ? "" : ApiPaths.normalise(base);
        version = version == null ? "" : version.strip();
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
     * Creates a specification without version.
     *
     * @param name              not {@code null}
     * @param source            not {@code null}
     * @param operations        {@code null} becomes empty
     * @param channels          {@code null} becomes empty; names are unique
     * @param messageOperations {@code null} becomes empty
     * @param findings          {@code null} becomes empty
     * @param base              {@code null}, blank and {@code /} become empty; a trailing slash is dropped
     */
    public ApiSpecification(final String name, final String source, final List<ApiOperation> operations,
            final List<ContractChannel> channels, final List<MessageOperation> messageOperations,
            final List<Finding> findings, final String base) {
        this(name, source, operations, channels, messageOperations, findings, base, null);
    }

    /**
     * The same specification read from another place, e.g. with its source relative to the workspace instead of
     * relative to the file that names it.
     *
     * @param otherSource where it was read from; not {@code null}
     * @return the specification with that source
     */
    public ApiSpecification withSource(final String otherSource) {
        return new ApiSpecification(name, otherSource, operations, channels, messageOperations, findings, base,
            version);
    }

    /**
     * Creates a specification whose operations start with no path of a server.
     *
     * @param name              not {@code null}
     * @param source            not {@code null}
     * @param operations        {@code null} becomes empty
     * @param channels          {@code null} becomes empty; names are unique
     * @param messageOperations {@code null} becomes empty
     * @param findings          {@code null} becomes empty
     */
    public ApiSpecification(final String name, final String source, final List<ApiOperation> operations,
            final List<ContractChannel> channels, final List<MessageOperation> messageOperations,
            final List<Finding> findings) {
        this(name, source, operations, channels, messageOperations, findings, null);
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

    /**
     * The path of an operation without the path of the server, e.g. {@code /stock/{isbn}} of
     * {@code /api/stock/{isbn}} for the server path {@code /api}.
     *
     * @param operation an operation of this specification
     * @return the path without the server path; the path itself if it does not start with it
     */
    public String withoutBase(final ApiOperation operation) {
        final String path = ApiPaths.normalise(operation.path());
        if (base.isEmpty() || !(path.equals(base) || path.startsWith(base + "/"))) {
            return path;
        }
        return path.length() == base.length() ? "/" : path.substring(base.length());
    }
}
