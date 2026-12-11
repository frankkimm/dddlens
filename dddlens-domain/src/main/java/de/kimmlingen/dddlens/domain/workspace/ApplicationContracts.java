package de.kimmlingen.dddlens.domain.workspace;

import java.util.List;
import java.util.Objects;

/**
 * Contracts of an application as the workspace declares them: the descriptions of interfaces it implements or uses,
 * and the channels of its code the workspace assigns to contract channels where no automatic assignment holds.
 *
 * @param application name of the application
 * @param apis        sources of the descriptions, e.g. AsyncAPI or OpenAPI files
 * @param channels    channels assigned in the workspace
 */
public record ApplicationContracts(String application, List<ApiSource> apis, List<ChannelDeclaration> channels) {

    /**
     * Validates the application and copies the lists.
     *
     * @param application name, not {@code null}
     * @param apis        sources; {@code null} becomes empty
     * @param channels    channels; {@code null} becomes empty
     */
    public ApplicationContracts {
        Objects.requireNonNull(application, "application");
        apis = apis == null ? List.of() : List.copyOf(apis);
        channels = channels == null ? List.of() : List.copyOf(channels);
    }

    /**
     * Tells whether the workspace declares anything for the application.
     *
     * @return {@code true} without descriptions and channels
     */
    public boolean isEmpty() {
        return apis.isEmpty() && channels.isEmpty();
    }

    /**
     * A channel of the code the workspace assigns to a contract channel.
     *
     * @param key      configuration key or constant name of the channel in the code
     * @param contract the contract channel: its name, or {@code specification#channel}
     */
    public record ChannelDeclaration(String key, String contract) {

        /**
         * Validates and strips both.
         *
         * @param key      key, not blank
         * @param contract contract channel, not blank
         */
        public ChannelDeclaration {
            if (key == null || key.isBlank()) {
                throw new IllegalArgumentException("a channel needs a key");
            }
            if (contract == null || contract.isBlank()) {
                throw new IllegalArgumentException("a channel needs a contract");
            }
            key = key.strip();
            contract = contract.strip();
        }
    }
}
