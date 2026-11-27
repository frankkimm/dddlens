package de.kimmlingen.dddlens.domain.usecase;

import java.util.Objects;

/**
 * Where the chain of a use case ends.
 *
 * @param kind   kind of the endpoint
 * @param name   name: table, client type or system, channel, application
 * @param detail further information, e.g. the target of a client; {@code null} if none
 * @param access     access to a table; {@link AccessKind#UNKNOWN} for other endpoints
 * @param configured {@code true} if the access is set in the configuration, not derived from method names
 */
public record Endpoint(EndpointKind kind, String name, String detail, AccessKind access, boolean configured)
        implements Comparable<Endpoint> {

    /**
     * Validates the components.
     *
     * @param kind       kind; required
     * @param name       name; required
     * @param detail     detail or {@code null}
     * @param access     access or {@code null} for unknown
     * @param configured access set in the configuration
     */
    public Endpoint {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(name, "name");
        access = access == null ? AccessKind.UNKNOWN : access;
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
