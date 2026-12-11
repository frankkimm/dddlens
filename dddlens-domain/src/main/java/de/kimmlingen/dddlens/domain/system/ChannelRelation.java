package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Technology;
import java.util.Comparator;
import java.util.Locale;
import java.util.Objects;

/**
 * Connection of two participants over a message channel: one sends, the other receives. Applications are connected
 * through the channel of a contract both are assigned to, or, without contract, through a channel of the same name.
 *
 * @param from            sending participant
 * @param to              receiving participant
 * @param channel         name of the channel: the contract channel, or the name in the code without contract
 * @param technology      messaging technology
 * @param contractChannel channel of the contract as {@code specification#channel}, or {@code null} without contract
 * @param subscription    subscription the receiver reads through, or {@code null}
 * @param basis           what the connection rests on
 */
public record ChannelRelation(String from, String to, String channel, Technology technology, String contractChannel,
        String subscription, Basis basis) implements Comparable<ChannelRelation> {

    private static final Comparator<ChannelRelation> ORDER = Comparator.comparing(ChannelRelation::channel)
        .thenComparing(ChannelRelation::technology).thenComparing(ChannelRelation::from)
        .thenComparing(ChannelRelation::to)
        .thenComparing(ChannelRelation::subscription, Comparator.nullsFirst(Comparator.naturalOrder()));

    /**
     * Validates the components; sender and receiver differ.
     *
     * @param from            sender
     * @param to              receiver
     * @param channel         channel name
     * @param technology      technology
     * @param contractChannel contract channel or {@code null}
     * @param subscription    subscription or {@code null}; blank becomes {@code null}
     * @param basis           basis; {@code null} becomes {@link Basis#CODE_NAME}
     */
    public ChannelRelation {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(channel, "channel");
        Objects.requireNonNull(technology, "technology");
        if (from.equals(to)) {
            throw new IllegalArgumentException("a channel relation connects two different applications");
        }
        subscription = subscription == null || subscription.isBlank() ? null : subscription.strip();
        basis = basis == null ? Basis.CODE_NAME : basis;
    }

    /**
     * Creates a connection over a channel of the same name in sender and receiver.
     *
     * @param from       sender
     * @param to         receiver
     * @param channel    channel name
     * @param technology technology
     */
    public ChannelRelation(final String from, final String to, final String channel, final Technology technology) {
        this(from, to, channel, technology, null, null, Basis.CODE_NAME);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public int compareTo(final ChannelRelation other) {
        return ORDER.compare(this, other);
    }

    /**
     * What a connection over a channel rests on.
     */
    public enum Basis {

        /** Sender and receiver name the channel alike in their code. */
        CODE_NAME,

        /** Sender and receiver reach the same name through the values of their configuration. */
        CONFIGURATION,

        /** Both are assigned to the same contract channel. */
        CONTRACT,

        /** The workspace declares the channel for an external system or assigns it to the contract channel. */
        WORKSPACE;

        /**
         * Name for reports and exports.
         *
         * @return the name in lower case
         */
        public String label() {
            return name().toLowerCase(Locale.ROOT).replace('_', '-');
        }
    }
}
