package de.kimmlingen.dddlens.domain.role;

/**
 * Family of a role. A type has at most one effective role per family.
 */
public enum RoleFamily {
    /** Building blocks of domain-driven design. */
    DDD,
    /** Ports and adapters of the hexagonal architecture. */
    HEXAGONAL
}
