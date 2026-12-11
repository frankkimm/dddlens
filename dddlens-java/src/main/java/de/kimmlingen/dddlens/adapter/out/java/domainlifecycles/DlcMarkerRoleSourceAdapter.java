package de.kimmlingen.dddlens.adapter.out.java.domainlifecycles;

import de.kimmlingen.dddlens.adapter.out.java.DlcMarkers;
import de.kimmlingen.dddlens.application.rolemodel.model.RoleSourceResult;
import de.kimmlingen.dddlens.application.rolemodel.model.SourceContext;
import de.kimmlingen.dddlens.application.rolemodel.model.TypeInventory;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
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
 * Contributes roles from DomainLifeCycles marker interfaces in the code, including markers inherited from supertypes
 * of the analysed application (as DomainLifeCycles itself treats them). Type arguments of the markers become role
 * details: the aggregate of a repository, the value type of an identity, the read model of a query handler.
 */
public class DlcMarkerRoleSourceAdapter implements RoleSourceExtension {

    /** Identifier of the extension. */
    public static final String ID = "java-domainlifecycles";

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
    public RoleSourceKind kind() {
        return RoleSourceKind.CODE_MARKER_DLC;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public RoleSourceResult contribute(final SourceContext context) {
        final TypeInventory inventory = context.inventory();
        final List<RoleAssignment> assignments = new ArrayList<>();
        final List<Finding> findings = new ArrayList<>();
        for (final TypeInfo info : inventory.types().values()) {
            final Map<Role, Found> markers = markers(info, inventory);
            info.supertypes().stream()
                .filter(supertype -> DlcMarkers.isUnknownMarker(supertype.qualifiedName()))
                .forEach(supertype -> findings.add(Finding.of(FindingCategory.UNKNOWN_MARKER, info.type(),
                    info.type().qualifiedName(), supertype.qualifiedName())));
            DlcMarkers.PRECEDENCE.stream().filter(markers::containsKey).findFirst().ifPresent(role -> {
                final Found found = markers.get(role);
                assignments.add(new RoleAssignment(info.type(), role, details(role, found.arguments()),
                    RoleSource.of(RoleSourceKind.CODE_MARKER_DLC, found.reference())));
            });
        }
        return new RoleSourceResult(assignments, findings);
    }

    private static Map<Role, Found> markers(final TypeInfo start, final TypeInventory inventory) {
        final Map<Role, Found> found = new LinkedHashMap<>();
        final ArrayDeque<TypeInfo> queue = new ArrayDeque<>();
        final Set<TypeRef> seen = new HashSet<>();
        queue.add(start);
        while (!queue.isEmpty()) {
            final TypeInfo current = queue.poll();
            for (final TypeRef supertype : current.supertypes()) {
                DlcMarkers.roleOf(supertype.qualifiedName()).ifPresent(role -> found.putIfAbsent(role,
                    new Found(reference(start, current, supertype),
                        current.supertypeArguments().getOrDefault(supertype, List.of()))));
                final TypeInfo next = inventory.types().get(supertype);
                if (next != null && seen.add(supertype)) {
                    queue.add(next);
                }
            }
        }
        return found;
    }

    private static String reference(final TypeInfo start, final TypeInfo declaring, final TypeRef marker) {
        final String simple = marker.simpleName();
        return start == declaring ? simple : simple + " via " + declaring.type().simpleName();
    }

    private static RoleDetails details(final Role role, final List<TypeRef> arguments) {
        return switch (role) {
            case REPOSITORY -> arguments.size() == 2 ? RoleDetails.none().withAggregate(arguments.get(1))
                : RoleDetails.none();
            case IDENTITY -> arguments.size() == 1 ? RoleDetails.none().withValueType(arguments.getFirst())
                : RoleDetails.none();
            case QUERY_HANDLER -> arguments.size() == 1
                ? new RoleDetails(null, null, null, null, arguments.getFirst(), false, null, null, null, null)
                : RoleDetails.none();
            default -> RoleDetails.none();
        };
    }

    /**
     * Marker found on a type or one of its supertypes.
     *
     * @param reference source reference, e.g. {@code AggregateRoot} or {@code Repository via OrderStore}
     * @param arguments type arguments of the marker
     */
    private record Found(String reference, List<TypeRef> arguments) {
    }
}
