package de.kimmlingen.dddlens.domain.role;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Architectural role of a type.
 */
public enum Role {
    /** Root entity of an aggregate. */
    AGGREGATE_ROOT(RoleFamily.DDD),
    /** Entity inside an aggregate. */
    ENTITY(RoleFamily.DDD),
    /** Value object. */
    VALUE_OBJECT(RoleFamily.DDD),
    /** Identity of an entity or aggregate. */
    IDENTITY(RoleFamily.DDD),
    /** Domain event. */
    DOMAIN_EVENT(RoleFamily.DDD),
    /** Repository of an aggregate. */
    REPOSITORY(RoleFamily.DDD),
    /** Domain service. */
    DOMAIN_SERVICE(RoleFamily.DDD),
    /** Application service (use case). */
    APPLICATION_SERVICE(RoleFamily.DDD),
    /** Command or query processed by an application service. */
    DOMAIN_COMMAND(RoleFamily.DDD),
    /** Read model returned by queries. */
    READ_MODEL(RoleFamily.DDD),
    /** Handler of queries. */
    QUERY_HANDLER(RoleFamily.DDD),
    /** Driven service towards another system or infrastructure (DomainLifeCycles outbound service). */
    OUTBOUND_SERVICE(RoleFamily.DDD),
    /**
     * Data type of the application layer, e.g. the result of a command. DomainLifeCycles has no marker for it; it is
     * never woven and appears in the domain picture, the adapter diagrams and the report.
     */
    APPLICATION_MODEL(RoleFamily.DDD),
    /** Port without direction. */
    PORT(RoleFamily.HEXAGONAL),
    /** Port offered to driving actors (inbound). */
    PRIMARY_PORT(RoleFamily.HEXAGONAL),
    /** Port needed from driven systems (outbound). */
    SECONDARY_PORT(RoleFamily.HEXAGONAL),
    /** Adapter driving the application. */
    PRIMARY_ADAPTER(RoleFamily.HEXAGONAL),
    /** Adapter implementing a secondary port. */
    SECONDARY_ADAPTER(RoleFamily.HEXAGONAL);

    private static final Map<String, Role> ALIASES = Map.of(
        "IN_PORT", PRIMARY_PORT,
        "OUT_PORT", SECONDARY_PORT,
        "IN_ADAPTER", PRIMARY_ADAPTER,
        "OUT_ADAPTER", SECONDARY_ADAPTER);

    private final RoleFamily family;

    Role(final RoleFamily family) {
        this.family = family;
    }

    /**
     * Returns the family of this role.
     *
     * @return the family
     */
    public RoleFamily family() {
        return family;
    }

    /**
     * Parses a role name including the aliases {@code IN_PORT}, {@code OUT_PORT}, {@code IN_ADAPTER} and
     * {@code OUT_ADAPTER}; case and hyphens are ignored.
     *
     * @param name role name
     * @return the role, empty if unknown
     */
    public static Optional<Role> parse(final String name) {
        if (name == null) {
            return Optional.empty();
        }
        final String normalized = name.trim().toUpperCase(Locale.ROOT).replace('-', '_');
        final Role alias = ALIASES.get(normalized);
        if (alias != null) {
            return Optional.of(alias);
        }
        for (final Role role : values()) {
            if (role.name().equals(normalized)) {
                return Optional.of(role);
            }
        }
        return Optional.empty();
    }
}
