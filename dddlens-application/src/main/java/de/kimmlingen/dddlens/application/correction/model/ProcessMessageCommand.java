package de.kimmlingen.dddlens.application.correction.model;

/**
 * Assigns a message of a process to a channel of the application or to a contract channel.
 *
 * @param application name of the application
 * @param message     name of the message
 * @param channel     name of the channel; {@code null} for a contract channel
 * @param contract    key of the contract channel; {@code null} for a channel
 */
public record ProcessMessageCommand(String application, String message, String channel, String contract) {

    /**
     * Checks that application, message and exactly one target are given.
     *
     * @param application not blank
     * @param message     not blank
     * @param channel     channel or {@code null}
     * @param contract    contract channel or {@code null}
     */
    public ProcessMessageCommand {
        if (application == null || application.isBlank() || message == null || message.isBlank()) {
            throw new IllegalArgumentException("the assignment needs application and message");
        }
        channel = channel == null || channel.isBlank() ? null : channel.strip();
        contract = contract == null || contract.isBlank() ? null : contract.strip();
        if ((channel == null) == (contract == null)) {
            throw new IllegalArgumentException("the assignment needs either a channel or a contract channel");
        }
    }
}
