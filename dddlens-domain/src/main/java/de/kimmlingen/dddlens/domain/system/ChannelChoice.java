package de.kimmlingen.dddlens.domain.system;

import java.util.List;
import java.util.Objects;

/**
 * A channel of the code without contract channel, with the contract channels to choose from, e.g. in the web
 * interface, which writes the choice into the workspace.
 *
 * @param application name of the application
 * @param channel     name or configuration key of the channel in the code
 * @param candidates  the contract channels to choose from, by name or as {@code specification#channel}; the fitting
 *                    ones first where some fit
 */
public record ChannelChoice(String application, String channel, List<String> candidates)
        implements Comparable<ChannelChoice> {

    /**
     * Validates the components and copies the candidates.
     *
     * @param application application, not {@code null}
     * @param channel     channel, not {@code null}
     * @param candidates  {@code null} becomes empty
     */
    public ChannelChoice {
        Objects.requireNonNull(application, "application");
        Objects.requireNonNull(channel, "channel");
        candidates = candidates == null ? List.of() : List.copyOf(candidates);
    }

    /** {@inheritDoc}. */
    @Override
    public int compareTo(final ChannelChoice other) {
        final int byApplication = application.compareTo(other.application);
        return byApplication != 0 ? byApplication : channel.compareTo(other.channel);
    }
}
