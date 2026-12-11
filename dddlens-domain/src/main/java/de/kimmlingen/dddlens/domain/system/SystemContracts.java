package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.api.ContractChannel;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * The contracts of the system: the descriptions of interfaces the workspace lists for its applications, the
 * assignments of the channels of the code to their channels and the choices for channels without assignment.
 *
 * @param specifications the descriptions by the application whose workspace entry lists them, sorted by application
 * @param assignments    the assignments, sorted
 * @param choices        channels without assignment with the contract channels to choose from, sorted
 */
public record SystemContracts(Map<String, List<ApiSpecification>> specifications,
        List<ChannelAssignment> assignments, List<ChannelChoice> choices) {

    /** No contracts. */
    public static final SystemContracts NONE = new SystemContracts(null, null, null);

    /**
     * Copies and sorts.
     *
     * @param specifications {@code null} becomes empty
     * @param assignments    {@code null} becomes empty
     * @param choices        {@code null} becomes empty
     */
    public SystemContracts {
        final Map<String, List<ApiSpecification>> copy = new TreeMap<>();
        if (specifications != null) {
            specifications.forEach((application, list) -> copy.put(application, List.copyOf(list)));
        }
        specifications = java.util.Collections.unmodifiableMap(copy);
        assignments = assignments == null ? List.of() : assignments.stream().sorted().toList();
        choices = choices == null ? List.of() : choices.stream().sorted().toList();
    }

    /**
     * The base name of the files of the diagram of a contract channel, the same for every output that draws or links
     * it.
     *
     * @param specification the description the channel belongs to
     * @param channel       the name of the channel
     * @return e.g. {@code contract-channel-shop-events-orderevents}
     */
    public static String diagramName(final String specification, final String channel) {
        final String cleaned = (specification + " " + channel).toLowerCase(java.util.Locale.ROOT)
            .replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        return "contract-channel-" + (cleaned.isEmpty() ? "root" : cleaned);
    }

    /**
     * Tells whether there are any contracts.
     *
     * @return {@code true} without descriptions
     */
    public boolean isEmpty() {
        return specifications.values().stream().allMatch(List::isEmpty);
    }

    /**
     * Returns the descriptions, each once, even if several applications list one.
     *
     * @return the descriptions in order of their names
     */
    public List<ApiSpecification> distinct() {
        final Map<String, ApiSpecification> result = new TreeMap<>();
        specifications.values().forEach(list -> list.forEach(spec -> result.putIfAbsent(spec.name(), spec)));
        return List.copyOf(result.values());
    }

    /**
     * Finds the assignment of a channel of an application.
     *
     * @param application the application
     * @param channel     name or key of the channel
     * @return the assignment, if any
     */
    public Optional<ChannelAssignment> assignment(final String application, final String channel) {
        return assignments.stream().filter(assignment -> assignment.application().equals(application)
            && assignment.channel().equals(channel)).findFirst();
    }

    /**
     * Finds a contract channel.
     *
     * @param specification name of the description
     * @param channel       name of the channel
     * @return the channel, if described
     */
    public Optional<ContractChannel> channel(final String specification, final String channel) {
        return distinct().stream().filter(spec -> spec.name().equals(specification)).findFirst()
            .flatMap(spec -> spec.channel(channel));
    }
}
