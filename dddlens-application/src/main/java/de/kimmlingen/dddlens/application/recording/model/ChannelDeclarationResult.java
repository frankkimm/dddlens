package de.kimmlingen.dddlens.application.recording.model;

import java.util.List;

/**
 * The channels the workspace file declares for an application or external system after a change.
 *
 * @param participant the application or external system
 * @param channels    its declared channels, e.g. {@code orders.out → orderEvents} or {@code receives orderEvents}
 */
public record ChannelDeclarationResult(String participant, List<String> channels) {

    /**
     * Copies the list.
     *
     * @param participant the participant
     * @param channels    {@code null} becomes empty
     */
    public ChannelDeclarationResult {
        channels = channels == null ? List.of() : List.copyOf(channels);
    }
}
