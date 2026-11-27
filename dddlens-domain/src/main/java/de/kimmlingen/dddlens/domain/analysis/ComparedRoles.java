package de.kimmlingen.dddlens.domain.analysis;

import de.kimmlingen.dddlens.domain.role.Role;
import java.util.List;
import java.util.Objects;

/**
 * The effective roles of one type in one of two compared role models: a role pair, ignored, or none.
 *
 * @param state  whether the type has roles, is ignored or has none
 * @param roles  the effective roles, DDD first; empty unless the state is {@link State#ROLES}
 * @param source where the roles come from, e.g. {@code rule use-cases} or {@code classes}; empty for none
 */
public record ComparedRoles(State state, List<Role> roles, String source) {

    /** Whether a type has roles. */
    public enum State {

        /** The type has a DDD role, a hexagonal role or both. */
        ROLES,

        /** The type is excluded by an ignore rule, an ignored package or class. */
        IGNORED,

        /** The type has no role. */
        NONE
    }

    /**
     * Validates the value.
     *
     * @param state  not {@code null}
     * @param roles  not empty with roles, empty otherwise
     * @param source {@code null} becomes empty
     */
    public ComparedRoles {
        Objects.requireNonNull(state, "state");
        roles = RoleCandidate.sortedRoles(roles, state);
        if (roles.isEmpty() == (state == State.ROLES)) {
            throw new IllegalArgumentException("roles belong to the state ROLES only: " + state + " " + roles);
        }
        source = source == null ? "" : source;
    }

    /**
     * A type without role.
     *
     * @return the value
     */
    public static ComparedRoles none() {
        return new ComparedRoles(State.NONE, List.of(), null);
    }

    /**
     * An ignored type.
     *
     * @param source what ignores it
     * @return the value
     */
    public static ComparedRoles ignored(final String source) {
        return new ComparedRoles(State.IGNORED, List.of(), source);
    }

    /**
     * A type with roles.
     *
     * @param roles  the roles, not empty
     * @param source where they come from
     * @return the value
     */
    public static ComparedRoles of(final List<Role> roles, final String source) {
        return new ComparedRoles(State.ROLES, roles, source);
    }

    /**
     * Tells whether two values agree; the source does not count.
     *
     * @param other the other value
     * @return {@code true} with the same state and roles
     */
    public boolean agreesWith(final ComparedRoles other) {
        return state == other.state && roles.equals(other.roles);
    }

    /**
     * Describes the roles, e.g. {@code APPLICATION_SERVICE, PRIMARY_PORT}, {@code ignored} or {@code none}.
     *
     * @return the description
     */
    public String describe() {
        return switch (state) {
            case ROLES -> String.join(", ", roles.stream().map(Role::name).toList());
            case IGNORED -> "ignored";
            case NONE -> "none";
        };
    }
}
