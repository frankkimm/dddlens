package de.kimmlingen.dddlens.domain.usecase;

import java.util.Objects;

/**
 * A call between two participants of a view or from a participant to an endpoint.
 *
 * @param from         qualified name of the calling participant
 * @param to           qualified name of the called participant or {@link Endpoint#id()} of an endpoint
 * @param viaInterface the call reaches an implementation through an interface with several implementations
 */
public record CallEdge(String from, String to, boolean viaInterface) implements Comparable<CallEdge> {

    /**
     * Validates the components.
     *
     * @param from         caller; required
     * @param to           callee; required
     * @param viaInterface through an interface
     */
    public CallEdge {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
    }

    @Override
    public int compareTo(final CallEdge other) {
        final int byFrom = from.compareTo(other.from);
        return byFrom != 0 ? byFrom : to.compareTo(other.to);
    }
}
