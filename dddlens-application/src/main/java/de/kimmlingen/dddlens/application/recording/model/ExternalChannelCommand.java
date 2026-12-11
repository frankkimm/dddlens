package de.kimmlingen.dddlens.application.recording.model;

import java.util.Objects;

/**
 * Declares in the workspace that an external system sends to or receives from a contract channel.
 *
 * @param system       the external system
 * @param sends        {@code true} if it sends, {@code false} if it receives
 * @param contract     the contract channel, {@code channel} or {@code specification#channel}
 * @param subscription the queue or subscription it reads through; {@code null} if it reads the address itself
 */
public record ExternalChannelCommand(String system, boolean sends, String contract, String subscription) {

    /**
     * Validates the components.
     *
     * @param system       not {@code null}
     * @param sends        direction
     * @param contract     not blank
     * @param subscription blank becomes {@code null}
     */
    public ExternalChannelCommand {
        Objects.requireNonNull(system, "system");
        if (contract == null || contract.isBlank()) {
            throw new IllegalArgumentException("contract must not be blank");
        }
        subscription = subscription == null || subscription.isBlank() ? null : subscription.strip();
    }
}
