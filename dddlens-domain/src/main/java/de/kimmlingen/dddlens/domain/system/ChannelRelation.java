package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Technology;
import java.util.Comparator;
import java.util.Objects;

/**
 * Connection of two applications over a named message channel: one sends, the other receives.
 *
 * @param from       sending application
 * @param to         receiving application
 * @param channel    name of the channel
 * @param technology messaging technology
 */
public record ChannelRelation(String from, String to, String channel, Technology technology)
        implements Comparable<ChannelRelation> {

    private static final Comparator<ChannelRelation> ORDER = Comparator.comparing(ChannelRelation::channel)
        .thenComparing(ChannelRelation::technology).thenComparing(ChannelRelation::from)
        .thenComparing(ChannelRelation::to);

    /**
     * Validates the components; sender and receiver differ.
     *
     * @param from       sender
     * @param to         receiver
     * @param channel    channel name
     * @param technology technology
     */
    public ChannelRelation {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(channel, "channel");
        Objects.requireNonNull(technology, "technology");
        if (from.equals(to)) {
            throw new IllegalArgumentException("a channel relation connects two different applications");
        }
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public int compareTo(final ChannelRelation other) {
        return ORDER.compare(this, other);
    }
}
