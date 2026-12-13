package de.kimmlingen.dddlens.domain.process;

import java.util.Locale;

/**
 * A message of a process connected to a message channel of the application or to a channel of a contract.
 *
 * @param process  key of the process
 * @param message  name of the message
 * @param channel  name of the channel; {@code null} if the message goes to a contract channel
 * @param contract key of the contract channel, {@code specification#channel}; {@code null} if the message goes to a
 *                 channel of the application
 * @param basis    how the connection is known
 */
public record MessageLink(String process, String message, String channel, String contract, Basis basis) {

    /**
     * Validates the components.
     *
     * @param process  not blank
     * @param message  not blank
     * @param channel  channel or {@code null}
     * @param contract contract channel or {@code null}; exactly one of both is given
     * @param basis    not {@code null}
     */
    public MessageLink {
        if (process == null || process.isBlank() || message == null || message.isBlank() || basis == null) {
            throw new IllegalArgumentException("a message link needs process, message and basis");
        }
        if ((channel == null) == (contract == null)) {
            throw new IllegalArgumentException("a message link needs either a channel or a contract channel");
        }
    }

    /**
     * How the connection between message and channel is known.
     */
    public enum Basis {

        /** The names agree, apart from case and special characters. */
        NAME,

        /** {@code processes.messages} of the configuration assigns it. */
        CONFIGURATION;

        /**
         * Name for exports, e.g. {@code name}.
         *
         * @return the name in lower case
         */
        public String label() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
