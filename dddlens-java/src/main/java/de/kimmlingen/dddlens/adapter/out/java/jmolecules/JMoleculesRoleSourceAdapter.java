package de.kimmlingen.dddlens.adapter.out.java.jmolecules;

import de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology;
import de.kimmlingen.dddlens.application.rolemodel.model.RoleSourceResult;
import de.kimmlingen.dddlens.application.rolemodel.model.SourceContext;
import de.kimmlingen.dddlens.application.rolemodel.model.TypeInventory;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import de.kimmlingen.dddlens.domain.role.RoleFamily;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import de.kimmlingen.dddlens.spi.Extension;
import de.kimmlingen.dddlens.spi.ExtensionKind;
import de.kimmlingen.dddlens.spi.RoleSourceExtension;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Contributes roles from jMolecules annotations (DDD, events, hexagonal architecture) and jMolecules DDD interfaces.
 * Interfaces are also found on supertypes of the analysed application; annotations only on the type itself. The
 * jMolecules libraries are not needed at run time: annotations and interfaces are recognised by name. As technology
 * of the language Java it tells the architecture profiles that the markers of jMolecules count like own markers.
 */
public class JMoleculesRoleSourceAdapter implements RoleSourceExtension, JavaTechnology {

    private static final String DDD = "org.jmolecules.ddd.annotation.";
    private static final String DDD_TYPES = "org.jmolecules.ddd.types.";
    private static final String EVENT = "org.jmolecules.event.annotation.";
    private static final String EVENT_TYPES = "org.jmolecules.event.types.";
    private static final String HEXAGONAL = "org.jmolecules.architecture.hexagonal.";

    /** Annotations by qualified name. */
    static final Map<String, Role> ANNOTATIONS = Map.ofEntries(
        Map.entry(DDD + "AggregateRoot", Role.AGGREGATE_ROOT),
        Map.entry(DDD + "Entity", Role.ENTITY),
        Map.entry(DDD + "ValueObject", Role.VALUE_OBJECT),
        Map.entry(DDD + "Repository", Role.REPOSITORY),
        Map.entry(DDD + "Service", Role.DOMAIN_SERVICE),
        Map.entry(EVENT + "DomainEvent", Role.DOMAIN_EVENT),
        Map.entry(HEXAGONAL + "Port", Role.PORT),
        Map.entry(HEXAGONAL + "PrimaryPort", Role.PRIMARY_PORT),
        Map.entry(HEXAGONAL + "SecondaryPort", Role.SECONDARY_PORT),
        Map.entry(HEXAGONAL + "PrimaryAdapter", Role.PRIMARY_ADAPTER),
        Map.entry(HEXAGONAL + "SecondaryAdapter", Role.SECONDARY_ADAPTER));

    /** Interfaces by qualified name. */
    static final Map<String, Role> INTERFACES = Map.of(
        DDD_TYPES + "AggregateRoot", Role.AGGREGATE_ROOT,
        DDD_TYPES + "Entity", Role.ENTITY,
        DDD_TYPES + "Identifier", Role.IDENTITY,
        DDD_TYPES + "ValueObject", Role.VALUE_OBJECT,
        DDD_TYPES + "Repository", Role.REPOSITORY,
        EVENT_TYPES + "DomainEvent", Role.DOMAIN_EVENT);

    private static final List<Role> PRECEDENCE = List.of(Role.AGGREGATE_ROOT, Role.ENTITY, Role.IDENTITY,
        Role.REPOSITORY, Role.DOMAIN_SERVICE, Role.DOMAIN_EVENT, Role.VALUE_OBJECT, Role.PRIMARY_PORT,
        Role.SECONDARY_PORT, Role.PRIMARY_ADAPTER, Role.SECONDARY_ADAPTER, Role.PORT);

    /** Identifier of the extension. */
    public static final String ID = "java-jmolecules";

    /**
     * {@inheritDoc}.
     */
    @Override
    public Extension describe() {
        return Extension.builtIn(ID, ExtensionKind.ROLE_SOURCE);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public void hints(final TechnologyHints.Builder hints) {
        hints.markers("org.jmolecules.");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public RoleSourceKind kind() {
        return RoleSourceKind.JMOLECULES;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public RoleSourceResult contribute(final SourceContext context) {
        final TypeInventory inventory = context.inventory();
        final List<RoleAssignment> assignments = new ArrayList<>();
        for (final TypeInfo info : inventory.types().values()) {
            final Map<Role, Found> found = new LinkedHashMap<>();
            for (final TypeRef annotation : info.annotations()) {
                final Role role = ANNOTATIONS.get(annotation.qualifiedName());
                if (role != null) {
                    found.putIfAbsent(role, new Found("@" + annotation.simpleName(), List.of()));
                }
            }
            interfaces(info, inventory, found);
            for (final RoleFamily family : RoleFamily.values()) {
                PRECEDENCE.stream().filter(role -> role.family() == family && found.containsKey(role)).findFirst()
                    .ifPresent(role -> assignments.add(new RoleAssignment(info.type(), role,
                        details(role, found.get(role).arguments()),
                        RoleSource.of(RoleSourceKind.JMOLECULES, found.get(role).reference()))));
            }
        }
        return new RoleSourceResult(assignments, List.of());
    }

    private static void interfaces(final TypeInfo start, final TypeInventory inventory, final Map<Role, Found> found) {
        final ArrayDeque<TypeInfo> queue = new ArrayDeque<>();
        final Set<TypeRef> seen = new HashSet<>();
        queue.add(start);
        while (!queue.isEmpty()) {
            final TypeInfo current = queue.poll();
            for (final TypeRef supertype : current.supertypes()) {
                final Role role = INTERFACES.get(supertype.qualifiedName());
                if (role != null) {
                    final String reference = start == current ? supertype.simpleName()
                        : supertype.simpleName() + " via " + current.type().simpleName();
                    found.putIfAbsent(role, new Found(reference,
                        current.supertypeArguments().getOrDefault(supertype, List.of())));
                }
                final TypeInfo next = inventory.types().get(supertype);
                if (next != null && seen.add(supertype)) {
                    queue.add(next);
                }
            }
        }
    }

    private static RoleDetails details(final Role role, final List<TypeRef> arguments) {
        // jMolecules: Repository<T extends AggregateRoot<T, ID>, ID extends Identifier>
        if (role == Role.REPOSITORY && arguments.size() == 2) {
            return RoleDetails.none().withAggregate(arguments.getFirst());
        }
        return RoleDetails.none();
    }

    /**
     * Annotation or interface found on a type.
     *
     * @param reference source reference, e.g. {@code @AggregateRoot}
     * @param arguments type arguments of an interface
     */
    private record Found(String reference, List<TypeRef> arguments) {
    }
}
