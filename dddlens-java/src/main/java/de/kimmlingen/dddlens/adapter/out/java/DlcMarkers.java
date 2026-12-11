package de.kimmlingen.dddlens.adapter.out.java;

import de.kimmlingen.dddlens.domain.role.Role;
import io.domainlifecycles.domain.types.AggregateRoot;
import io.domainlifecycles.domain.types.ApplicationService;
import io.domainlifecycles.domain.types.DomainCommand;
import io.domainlifecycles.domain.types.DomainEvent;
import io.domainlifecycles.domain.types.DomainService;
import io.domainlifecycles.domain.types.Entity;
import io.domainlifecycles.domain.types.Identity;
import io.domainlifecycles.domain.types.OutboundService;
import io.domainlifecycles.domain.types.QueryHandler;
import io.domainlifecycles.domain.types.ReadModel;
import io.domainlifecycles.domain.types.Repository;
import io.domainlifecycles.domain.types.ValueObject;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * DomainLifeCycles marker interfaces and the roles they express.
 */
public final class DlcMarkers {

    /** Markers by role, in order of precedence when a type carries several (most specific first). */
    public static final Map<Role, Class<?>> BY_ROLE = Map.ofEntries(
        Map.entry(Role.AGGREGATE_ROOT, AggregateRoot.class),
        Map.entry(Role.ENTITY, Entity.class),
        Map.entry(Role.IDENTITY, Identity.class),
        Map.entry(Role.VALUE_OBJECT, ValueObject.class),
        Map.entry(Role.DOMAIN_EVENT, DomainEvent.class),
        Map.entry(Role.DOMAIN_COMMAND, DomainCommand.class),
        Map.entry(Role.REPOSITORY, Repository.class),
        Map.entry(Role.QUERY_HANDLER, QueryHandler.class),
        Map.entry(Role.OUTBOUND_SERVICE, OutboundService.class),
        Map.entry(Role.DOMAIN_SERVICE, DomainService.class),
        Map.entry(Role.APPLICATION_SERVICE, ApplicationService.class),
        Map.entry(Role.READ_MODEL, ReadModel.class));

    /** Precedence among markers of one type. */
    public static final List<Role> PRECEDENCE = List.of(Role.AGGREGATE_ROOT, Role.ENTITY, Role.IDENTITY, Role.REPOSITORY,
        Role.QUERY_HANDLER, Role.OUTBOUND_SERVICE, Role.DOMAIN_SERVICE, Role.APPLICATION_SERVICE, Role.DOMAIN_EVENT,
        Role.DOMAIN_COMMAND, Role.READ_MODEL, Role.VALUE_OBJECT);

    /** Package of the DomainLifeCycles marker types. */
    public static final String PACKAGE = "io.domainlifecycles.domain.types";

    /** DomainLifeCycles types that are no role markers of dddlens. */
    private static final Set<String> NO_ROLE = Set.of("Validatable", "ServiceKind", "BoundedContext");

    private DlcMarkers() {
    }

    /**
     * Returns the role of a marker interface.
     *
     * @param qualifiedName qualified name of a supertype
     * @return the role, empty if the type is no known marker
     */
    public static Optional<Role> roleOf(final String qualifiedName) {
        return BY_ROLE.entrySet().stream()
            .filter(entry -> entry.getValue().getName().equals(qualifiedName))
            .map(Map.Entry::getKey)
            .findFirst();
    }

    /**
     * Tells whether a type is a DomainLifeCycles type that dddlens does not know as a role (reported as hint).
     *
     * @param qualifiedName qualified name of a supertype
     * @return {@code true} for unknown markers of the DomainLifeCycles package
     */
    public static boolean isUnknownMarker(final String qualifiedName) {
        if (!qualifiedName.startsWith(PACKAGE + ".") || roleOf(qualifiedName).isPresent()) {
            return false;
        }
        final String simple = qualifiedName.substring(PACKAGE.length() + 1);
        return !simple.contains(".") && !NO_ROLE.contains(simple);
    }
}
