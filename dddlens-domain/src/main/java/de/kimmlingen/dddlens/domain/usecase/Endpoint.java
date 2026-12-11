package de.kimmlingen.dddlens.domain.usecase;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * Where the chain of a use case ends.
 *
 * @param kind   kind of the endpoint
 * @param name   name: table, client type or system, channel, application
 * @param detail further information, e.g. the target of a client; {@code null} if none
 * @param access     access to a table; {@link AccessKind#UNKNOWN} for other endpoints
 * @param configured {@code true} if the access is set in the configuration, not derived from method names
 * @param contractChannel title of the contract channel a channel is assigned to in the system overview, else its
 *                        name; {@code null} for other endpoints and without assignment
 * @param uses       what the use case does with the entries of a table, as the names of the port methods tell;
 *                   empty for other endpoints
 */
public record Endpoint(EndpointKind kind, String name, String detail, AccessKind access, boolean configured,
        String contractChannel, Set<TableUse> uses) implements Comparable<Endpoint> {

    /**
     * Validates the components.
     *
     * @param kind            kind; required
     * @param name            name; required
     * @param detail          detail or {@code null}
     * @param access          access or {@code null} for unknown
     * @param configured      access set in the configuration
     * @param contractChannel contract channel or {@code null}
     * @param uses            uses of the entries; {@code null} becomes empty
     */
    public Endpoint {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(name, "name");
        access = access == null ? AccessKind.UNKNOWN : access;
        uses = uses == null || uses.isEmpty() ? Set.of()
            : Collections.unmodifiableSet(EnumSet.copyOf(uses));
    }

    /**
     * Creates an endpoint without uses of the entries.
     *
     * @param kind            kind; required
     * @param name            name; required
     * @param detail          detail or {@code null}
     * @param access          access or {@code null} for unknown
     * @param configured      access set in the configuration
     * @param contractChannel contract channel or {@code null}
     */
    public Endpoint(final EndpointKind kind, final String name, final String detail, final AccessKind access,
            final boolean configured, final String contractChannel) {
        this(kind, name, detail, access, configured, contractChannel, null);
    }

    /**
     * Returns the same endpoint with further uses of the entries.
     *
     * @param more the further uses
     * @return the endpoint
     */
    public Endpoint withUses(final Set<TableUse> more) {
        final Set<TableUse> all = EnumSet.noneOf(TableUse.class);
        all.addAll(uses);
        all.addAll(more);
        return new Endpoint(kind, name, detail, access, configured, contractChannel, all);
    }

    /**
     * Creates an endpoint without contract channel.
     *
     * @param kind       kind; required
     * @param name       name; required
     * @param detail     detail or {@code null}
     * @param access     access or {@code null} for unknown
     * @param configured access set in the configuration
     */
    public Endpoint(final EndpointKind kind, final String name, final String detail, final AccessKind access,
            final boolean configured) {
        this(kind, name, detail, access, configured, null);
    }

    /**
     * Returns the same endpoint with the contract channel it is assigned to.
     *
     * @param channel title or name of the contract channel; {@code null} for none
     * @return the endpoint
     */
    public Endpoint withContractChannel(final String channel) {
        return new Endpoint(kind, name, detail, access, configured, channel, uses);
    }

    /**
     * Creates an endpoint whose access is derived from method names.
     *
     * @param kind   kind; required
     * @param name   name; required
     * @param detail detail or {@code null}
     * @param access access or {@code null} for unknown
     */
    public Endpoint(final EndpointKind kind, final String name, final String detail, final AccessKind access) {
        this(kind, name, detail, access, false);
    }

    /**
     * Returns the key of the endpoint in the edges of a view.
     *
     * @return kind and name, e.g. {@code TABLE:orders}
     */
    public String id() {
        return kind + ":" + name;
    }

    @Override
    public int compareTo(final Endpoint other) {
        final int byKind = kind.compareTo(other.kind);
        return byKind != 0 ? byKind : name.compareTo(other.name);
    }
}
