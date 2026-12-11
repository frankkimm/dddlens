package de.kimmlingen.dddlens.domain.api;

import java.util.List;
import java.util.Objects;

/**
 * An operation of a contract on one of its channels, seen from the application the contract describes.
 *
 * @param name      name of the operation in the contract
 * @param direction whether the described application sends or receives
 * @param channel   name of the channel in the contract
 * @param messages  names of the messages of the operation; empty means all messages of the channel
 */
public record MessageOperation(String name, Direction direction, String channel, List<String> messages) {

    /**
     * Validates the components and copies the messages.
     *
     * @param name      name, not blank
     * @param direction direction, not {@code null}
     * @param channel   channel name, not blank
     * @param messages  message names; {@code null} becomes empty
     */
    public MessageOperation {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("an operation needs a name");
        }
        if (channel == null || channel.isBlank()) {
            throw new IllegalArgumentException("an operation needs a channel");
        }
        Objects.requireNonNull(direction, "direction");
        name = name.strip();
        channel = channel.strip();
        messages = messages == null ? List.of() : List.copyOf(messages);
    }

    /**
     * Direction of an operation, seen from the described application.
     */
    public enum Direction {

        /** The application sends to the channel. */
        SEND,

        /** The application receives from the channel. */
        RECEIVE;

        /**
         * The other direction, e.g. for contracts that describe the view of the other side.
         *
         * @return the reversed direction
         */
        public Direction reversed() {
            return this == SEND ? RECEIVE : SEND;
        }
    }
}
