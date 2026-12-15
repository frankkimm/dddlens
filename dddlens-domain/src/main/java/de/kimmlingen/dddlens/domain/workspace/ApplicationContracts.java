package de.kimmlingen.dddlens.domain.workspace;

import java.util.List;
import java.util.Objects;

/**
 * Contracts of an application as the workspace declares them: the descriptions of interfaces it implements or uses,
 * the channels of its code the workspace assigns to contract channels where no automatic assignment holds, and
 * further sources of its process models.
 *
 * @param application name of the application
 * @param apis        sources of the descriptions, e.g. AsyncAPI or OpenAPI files
 * @param channels    channels assigned in the workspace
 * @param processes   further sources of process models
 * @param consumesApis sources of the descriptions of HTTP operations the application uses, in the same forms as
 *                     {@code apis}
 */
public record ApplicationContracts(String application, List<ApiSource> apis, List<ChannelDeclaration> channels,
        List<ProcessSource> processes, List<ApiSource> consumesApis) {

    /**
     * Validates the application and copies the lists.
     *
     * @param application  name, not {@code null}
     * @param apis         sources; {@code null} becomes empty
     * @param channels     channels; {@code null} becomes empty
     * @param processes    sources of process models; {@code null} becomes empty
     * @param consumesApis sources of used descriptions; {@code null} becomes empty
     */
    public ApplicationContracts {
        processes = processes == null ? List.of() : List.copyOf(processes);
        consumesApis = consumesApis == null ? List.of() : List.copyOf(consumesApis);
        Objects.requireNonNull(application, "application");
        apis = apis == null ? List.of() : List.copyOf(apis);
        channels = channels == null ? List.of() : List.copyOf(channels);
    }

    /**
     * Creates the contracts without used descriptions.
     *
     * @param application name
     * @param apis        sources of descriptions
     * @param channels    channels
     * @param processes   sources of process models
     */
    public ApplicationContracts(final String application, final List<ApiSource> apis,
            final List<ChannelDeclaration> channels, final List<ProcessSource> processes) {
        this(application, apis, channels, processes, null);
    }

    /**
     * Creates the contracts without further sources of process models.
     *
     * @param application name
     * @param apis        sources of descriptions
     * @param channels    channels
     */
    public ApplicationContracts(final String application, final List<ApiSource> apis,
            final List<ChannelDeclaration> channels) {
        this(application, apis, channels, null);
    }

    /**
     * Tells whether the workspace declares anything for the application.
     *
     * @return {@code true} without descriptions, used descriptions, channels and sources of process models
     */
    public boolean isEmpty() {
        return apis.isEmpty() && channels.isEmpty() && processes.isEmpty() && consumesApis.isEmpty();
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
