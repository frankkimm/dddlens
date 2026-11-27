package de.kimmlingen.dddlens.domain.analysis;

import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.List;

/**
 * Section of the generated configuration a rule or single assignment belongs to; the sections follow the layers from
 * the inside out. The section follows from the roles, so that the order does not depend on package names.
 */
public enum RuleSection {

    /** Aggregates, entities, values, identities, events and domain services. */
    DOMAIN,

    /** Use cases and their commands. */
    INBOUND_PORTS,

    /** Application services, handlers, read models and other data types of the application. */
    APPLICATION,

    /** Repositories and other outbound ports. */
    OUTBOUND_PORTS,

    /** Primary and secondary adapters. */
    ADAPTERS,

    /** Types to be ignored. */
    IGNORED;

    /**
     * Determines the section of proposed roles.
     *
     * @param roles the roles, empty for an ignored type
     * @param kind  kind of the matched types, {@code null} if unknown
     * @return the section
     */
    public static RuleSection of(final List<Role> roles, final TypeKind kind) {
        if (roles.isEmpty()) {
            return IGNORED;
        }
        if (roles.contains(Role.PRIMARY_ADAPTER) || roles.contains(Role.SECONDARY_ADAPTER)) {
            return ADAPTERS;
        }
        if (roles.contains(Role.PRIMARY_PORT) || roles.contains(Role.DOMAIN_COMMAND)
            || roles.contains(Role.APPLICATION_SERVICE) && kind == TypeKind.INTERFACE) {
            return INBOUND_PORTS;
        }
        return switch (roles.getFirst()) {
            case AGGREGATE_ROOT, ENTITY, VALUE_OBJECT, IDENTITY, DOMAIN_EVENT, DOMAIN_SERVICE -> DOMAIN;
            case REPOSITORY, OUTBOUND_SERVICE, PORT, SECONDARY_PORT -> OUTBOUND_PORTS;
            default -> APPLICATION;
        };
    }
}
