package de.kimmlingen.dddlens.domain.role;

import java.util.List;
import java.util.Objects;

/**
 * Effective role of a type within one family, together with all assignments it overruled.
 *
 * @param effective the winning assignment
 * @param overruled assignments of the same family with lower precedence, sorted
 */
public record ResolvedRole(RoleAssignment effective, List<RoleAssignment> overruled) {

    /**
     * Validates the components.
     *
     * @param effective the winning assignment
     * @param overruled overruled assignments; {@code null} becomes empty
     */
    public ResolvedRole {
        Objects.requireNonNull(effective, "effective");
        overruled = overruled == null ? List.of() : List.copyOf(overruled);
    }

    /**
     * Returns the effective role.
     *
     * @return the role
     */
    public Role role() {
        return effective.role();
    }

    /**
     * Returns the details of the effective assignment.
     *
     * @return the details
     */
    public RoleDetails details() {
        return effective.details();
    }

    /**
     * Returns a copy whose effective assignment carries other details (e.g. a derived identity field).
     *
     * @param details the details
     * @return the copy
     */
    public ResolvedRole withDetails(final RoleDetails details) {
        return new ResolvedRole(effective.withDetails(details), overruled);
    }
}
