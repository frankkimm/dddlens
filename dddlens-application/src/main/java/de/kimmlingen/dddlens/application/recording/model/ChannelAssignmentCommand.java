package de.kimmlingen.dddlens.application.recording.model;

import java.util.Objects;

/**
 * Assigns a channel of the code of an application to a contract channel in the workspace.
 *
 * @param application the application
 * @param key         configuration key or constant name of the channel in the code
 * @param contract    the contract channel, {@code channel} or {@code specification#channel}
 */
public record ChannelAssignmentCommand(String application, String key, String contract) {

    /**
     * Validates the components.
     *
     * @param application not {@code null}
     * @param key         not blank
     * @param contract    not blank
     */
    public ChannelAssignmentCommand {
        Objects.requireNonNull(application, "application");
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("key must not be blank");
        }
        if (contract == null || contract.isBlank()) {
            throw new IllegalArgumentException("contract must not be blank");
        }
    }
}
