package de.kimmlingen.dddlens.domain.role;

import java.util.Optional;

/**
 * Effective roles of a type: at most one DDD role and at most one hexagonal role.
 *
 * @param ddd       effective DDD role, {@code null} if none
 * @param hexagonal effective hexagonal role, {@code null} if none
 */
public record ResolvedRoles(ResolvedRole ddd, ResolvedRole hexagonal) {

    /**
     * Returns the effective DDD role.
     *
     * @return the role, empty if none
     */
    public Optional<ResolvedRole> dddRole() {
        return Optional.ofNullable(ddd);
    }

    /**
     * Returns the effective hexagonal role.
     *
     * @return the role, empty if none
     */
    public Optional<ResolvedRole> hexagonalRole() {
        return Optional.ofNullable(hexagonal);
    }

    /**
     * Tells whether the type has the given effective role.
     *
     * @param role the role
     * @return {@code true} if the DDD or hexagonal role equals it
     */
    public boolean has(final Role role) {
        return ddd != null && ddd.role() == role || hexagonal != null && hexagonal.role() == role;
    }

    /**
     * Tells whether no role is set.
     *
     * @return {@code true} if neither family has a role
     */
    public boolean isEmpty() {
        return ddd == null && hexagonal == null;
    }

    /**
     * Returns a copy with another DDD role.
     *
     * @param role the role
     * @return the copy
     */
    public ResolvedRoles withDdd(final ResolvedRole role) {
        return new ResolvedRoles(role, hexagonal);
    }
}
