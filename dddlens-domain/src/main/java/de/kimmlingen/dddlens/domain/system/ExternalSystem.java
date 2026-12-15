package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.context.Classification;
import de.kimmlingen.dddlens.domain.workspace.SystemName;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Participant of the system without code in the workspace, such as a front end or a partner system.
 *
 * @param name        unique name in the workspace
 * @param kind        kind of the system
 * @param description    description for the report, or {@code null}
 * @param classification declared classification, or {@code null}
 * @param status         whether the system exists or is planned
 * @param sends          contract channels the system sends to
 * @param receives       contract channels the system receives from
 * @param system         the system it belongs to, e.g. a product system of the catalogue, or {@code null}
 */
public record ExternalSystem(String name, Kind kind, String description, Classification classification,
        SystemStatus status, List<ChannelUse> sends, List<ChannelUse> receives, String system) {

    /**
     * Validates the components.
     *
     * @param name           name, not blank
     * @param kind           kind
     * @param description    description or {@code null}; blank becomes {@code null}
     * @param classification classification or {@code null}
     * @param status         status; {@code null} becomes {@link SystemStatus#ACTIVE}
     * @param sends          sent channels; {@code null} becomes empty
     * @param receives       received channels; {@code null} becomes empty
     * @param system         system or {@code null}; blank becomes {@code null}
     */
    public ExternalSystem {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("an external system needs a name");
        }
        name = name.strip();
        system = SystemName.checked(system, "external system " + name);
        Objects.requireNonNull(kind, "kind");
        description = description == null || description.isBlank() ? null : description.strip();
        status = status == null ? SystemStatus.ACTIVE : status;
        sends = sends == null ? List.of() : List.copyOf(sends);
        receives = receives == null ? List.of() : List.copyOf(receives);
    }

    /**
     * Creates an external system that uses no message channels.
     *
     * @param name           name, not blank
     * @param kind           kind
     * @param description    description or {@code null}
     * @param classification classification or {@code null}
     * @param status         status or {@code null}
     */
    public ExternalSystem(final String name, final Kind kind, final String description,
            final Classification classification, final SystemStatus status) {
        this(name, kind, description, classification, status, null, null);
    }

    /**
     * Returns this system with the contract channels it sends to and receives from.
     *
     * @param sent     sent channels
     * @param received received channels
     * @return the system with the channels
     */
    public ExternalSystem withChannels(final List<ChannelUse> sent, final List<ChannelUse> received) {
        return new ExternalSystem(name, kind, description, classification, status, sent, received, system);
    }

    /**
     * Creates an external system without system it belongs to.
     *
     * @param name           name, not blank
     * @param kind           kind
     * @param description    description or {@code null}
     * @param classification classification or {@code null}
     * @param status         status or {@code null}
     * @param sends          sent channels or {@code null}
     * @param receives       received channels or {@code null}
     */
    public ExternalSystem(final String name, final Kind kind, final String description,
            final Classification classification, final SystemStatus status, final List<ChannelUse> sends,
            final List<ChannelUse> receives) {
        this(name, kind, description, classification, status, sends, receives, null);
    }

    /**
     * Creates an existing external system without classification.
     *
     * @param name        name, not blank
     * @param kind        kind
     * @param description description or {@code null}
     */
    public ExternalSystem(final String name, final Kind kind, final String description) {
        this(name, kind, description, null, SystemStatus.ACTIVE);
    }

    /**
     * Tells whether the system is only planned.
     *
     * @return {@code true} for a planned system
     */
    public boolean planned() {
        return status == SystemStatus.PLANNED;
    }

    /**
     * Kind of an external system.
     */
    public enum Kind {

        /** User interface that calls the applications. */
        FRONTEND,

        /** Other system the applications call or that calls them. */
        PARTNER,

        /** Database of one or more applications. */
        DATABASE;

        /**
         * Name as written in the workspace file.
         *
         * @return the name in lower case
         */
        public String fileName() {
            return name().toLowerCase(Locale.ROOT);
        }

        /**
         * Finds a kind by its name in the workspace file.
         *
         * @param name the name, case-insensitive
         * @return the kind, if known
         */
        public static Optional<Kind> ofFileName(final String name) {
            if (name == null) {
                return Optional.empty();
            }
            final String wanted = name.strip().toLowerCase(Locale.ROOT);
            return Arrays.stream(values()).filter(kind -> kind.fileName().equals(wanted)).findFirst();
        }
    }
}
