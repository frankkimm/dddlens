package de.kimmlingen.dddlens.application.rolemodel.service;

import de.kimmlingen.dddlens.application.rolemodel.model.TypeInventory;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Heuristic {@code inheritRoleToSubtypes}: a type without DDD role inherits the DDD role that the configuration
 * assigns to its nearest supertype (e.g. a handler inherits the role of its use case interface). Roles from code are
 * not inherited this way, because the code already expresses them through the type hierarchy.
 */
public final class SubtypeRoleInheritance {

    /** Name of the switch, used as source reference. */
    public static final String SWITCH = "inheritRoleToSubtypes";

    private SubtypeRoleInheritance() {
    }

    /**
     * Derives the inherited assignments.
     *
     * @param inventory the types
     * @param roles     roles resolved without heuristics
     * @return assignments with source {@link RoleSourceKind#HEURISTIC}
     */
    public static List<RoleAssignment> derive(final TypeInventory inventory, final Map<TypeRef, ResolvedRoles> roles) {
        final List<RoleAssignment> derived = new ArrayList<>();
        for (final TypeInfo info : inventory.types().values()) {
            final ResolvedRoles own = roles.get(info.type());
            if (own != null && own.ddd() != null) {
                continue;
            }
            final ArrayDeque<TypeRef> queue = new ArrayDeque<>(info.supertypes());
            final Set<TypeRef> seen = new HashSet<>();
            while (!queue.isEmpty()) {
                final TypeRef supertype = queue.poll();
                if (!seen.add(supertype)) {
                    continue;
                }
                final ResolvedRoles inherited = roles.get(supertype);
                final ResolvedRole ddd = inherited == null ? null : inherited.ddd();
                if (ddd != null && !ddd.effective().source().kind().isCode()) {
                    derived.add(new RoleAssignment(info.type(), ddd.role(), ddd.details(),
                        RoleSource.of(RoleSourceKind.HEURISTIC, SWITCH + " via " + supertype.simpleName())));
                    break;
                }
                final TypeInfo next = inventory.types().get(supertype);
                if (next != null) {
                    queue.addAll(next.supertypes());
                }
            }
        }
        return derived;
    }
}
