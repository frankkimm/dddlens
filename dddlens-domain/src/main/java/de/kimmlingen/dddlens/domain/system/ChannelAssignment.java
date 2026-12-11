package de.kimmlingen.dddlens.domain.system;

import java.util.Comparator;
import java.util.Locale;
import java.util.Objects;

/**
 * Assignment of a channel of an application to a channel of a contract.
 *
 * @param application     name of the application
 * @param channel         name of the channel in the code: a constant name or a configuration key
 * @param specification   name of the specification that describes the contract channel
 * @param contractChannel name of the channel in the contract
 * @param basis           what the assignment rests on
 */
public record ChannelAssignment(String application, String channel, String specification, String contractChannel,
        Basis basis) implements Comparable<ChannelAssignment> {

    private static final Comparator<ChannelAssignment> ORDER = Comparator.comparing(ChannelAssignment::application)
        .thenComparing(ChannelAssignment::channel).thenComparing(ChannelAssignment::specification)
        .thenComparing(ChannelAssignment::contractChannel);

    /**
     * Validates the components.
     *
     * @param application     application, not {@code null}
     * @param channel         channel, not {@code null}
     * @param specification   specification, not {@code null}
     * @param contractChannel contract channel, not {@code null}
     * @param basis           basis, not {@code null}
     */
    public ChannelAssignment {
        Objects.requireNonNull(application, "application");
        Objects.requireNonNull(channel, "channel");
        Objects.requireNonNull(specification, "specification");
        Objects.requireNonNull(contractChannel, "contractChannel");
        Objects.requireNonNull(basis, "basis");
    }

    /** {@inheritDoc}. */
    @Override
    public int compareTo(final ChannelAssignment other) {
        return ORDER.compare(this, other);
    }

    /**
     * What an assignment rests on, in the order they are tried.
     */
    public enum Basis {

        /** The workspace names the contract channel. */
        WORKSPACE,

        /** The types sent or received in the code are messages of the contract channel. */
        MESSAGE_TYPE,

        /** The name or a configured value of the channel is the address of the contract channel. */
        ADDRESS;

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
