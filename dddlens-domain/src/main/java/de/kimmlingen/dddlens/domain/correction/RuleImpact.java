package de.kimmlingen.dddlens.domain.correction;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * What a change of the rules or parts does, from the roles and parts of the types before and after it as a run
 * resolves them: which types a rule matches, whose role or part changes and where a rule does not take effect.
 */
public final class RuleImpact {

    /**
     * Compares two states.
     *
     * @param before      roles before the change
     * @param after       roles after the change
     * @param partsBefore part of each type before; empty without parts
     * @param partsAfter  part of each type after
     * @param refsBefore  identifiers of the changed or removed rules as the state before names them
     * @param refsAfter   identifiers of the new or changed rules as the state after names them
     * @return the impact
     */
    public Impact compare(final Map<TypeRef, ResolvedRoles> before, final Map<TypeRef, ResolvedRoles> after,
            final Map<TypeRef, String> partsBefore, final Map<TypeRef, String> partsAfter, final Set<String> refsBefore,
            final Set<String> refsAfter) {
        Objects.requireNonNull(before, "before");
        Objects.requireNonNull(after, "after");
        final SortedSet<TypeRef> hits = new TreeSet<>();
        hits.addAll(hitBy(before, refsBefore));
        hits.addAll(hitBy(after, refsAfter));
        final SortedSet<TypeRef> types = new TreeSet<>(before.keySet());
        types.addAll(after.keySet());
        types.addAll(partsBefore.keySet());
        types.addAll(partsAfter.keySet());
        final List<Change> changed = new ArrayList<>();
        for (final TypeRef type : types) {
            final List<Role> old = roles(before.get(type));
            final List<Role> now = roles(after.get(type));
            final String oldPart = partsBefore.get(type);
            final String newPart = partsAfter.get(type);
            if (!old.equals(now) || !Objects.equals(oldPart, newPart)) {
                changed.add(new Change(type, old, now, oldPart, newPart));
            }
        }
        final List<NotApplied> notApplied = new ArrayList<>();
        after.forEach((type, roles) -> resolved(roles).forEach(resolved -> resolved.overruled().stream()
            .filter(assignment -> isRule(assignment, refsAfter)).findFirst()
            .ifPresent(overruled -> notApplied.add(notApplied(type, resolved.effective())))));
        notApplied.sort((first, second) -> first.type().compareTo(second.type()));
        return new Impact(List.copyOf(hits), changed, notApplied);
    }

    /**
     * Counts how many types a rule matches and how many of them get their role from it.
     *
     * @param roles roles of the types
     * @param ref   identifier of the rule
     * @return the counts
     */
    public Use use(final Map<TypeRef, ResolvedRoles> roles, final String ref) {
        final int hits = hitBy(roles, Set.of(ref)).size();
        int effective = 0;
        for (final ResolvedRoles resolved : roles.values()) {
            if (resolved(resolved).anyMatch(role -> isRule(role.effective(), Set.of(ref)))) {
                effective++;
            }
        }
        return new Use(hits, effective);
    }

    private static SortedSet<TypeRef> hitBy(final Map<TypeRef, ResolvedRoles> roles, final Set<String> refs) {
        final SortedSet<TypeRef> hits = new TreeSet<>();
        roles.forEach((type, resolved) -> {
            if (resolved(resolved).anyMatch(role -> isRule(role.effective(), refs)
                || role.overruled().stream().anyMatch(assignment -> isRule(assignment, refs)))) {
                hits.add(type);
            }
        });
        return hits;
    }

    private static NotApplied notApplied(final TypeRef type, final RoleAssignment effective) {
        final RoleSourceKind kind = effective.source().kind();
        final Reason reason = kind.isCode() ? Reason.CODE
            : kind == RoleSourceKind.YAML_CLASS ? Reason.SINGLE_ENTRY : Reason.SHADOWED;
        return new NotApplied(type, reason, effective.source().ref().isEmpty() ? kind.name()
            : effective.source().ref());
    }

    private static boolean isRule(final RoleAssignment assignment, final Set<String> refs) {
        return assignment.source().kind() == RoleSourceKind.YAML_RULE && refs.contains(assignment.source().ref());
    }

    private static Stream<ResolvedRole> resolved(final ResolvedRoles roles) {
        return roles == null ? Stream.empty() : Stream.of(roles.dddRole(), roles.hexagonalRole())
            .flatMap(Optional::stream);
    }

    private static List<Role> roles(final ResolvedRoles roles) {
        return resolved(roles).map(ResolvedRole::role).toList();
    }

    /**
     * The impact of a change.
     *
     * @param hits       types the changed rules match before or after
     * @param changed    types whose roles or part change
     * @param notApplied types the new rules match without taking effect, with the reason
     */
    public record Impact(List<TypeRef> hits, List<Change> changed, List<NotApplied> notApplied) {
    }

    /**
     * A type whose roles or part change.
     *
     * @param type       the type
     * @param before     roles before
     * @param after      roles after
     * @param partBefore part before; {@code null} without
     * @param partAfter  part after; {@code null} without
     */
    public record Change(TypeRef type, List<Role> before, List<Role> after, String partBefore, String partAfter) {
    }

    /**
     * A type a rule matches without taking effect.
     *
     * @param type   the type
     * @param reason why
     * @param by     the marker, single assignment or rule that takes effect instead
     */
    public record NotApplied(TypeRef type, Reason reason, String by) {
    }

    /**
     * How many types a rule matches.
     *
     * @param hits      types it matches
     * @param effective types that get their role from it
     */
    public record Use(int hits, int effective) {

        /**
         * Tells whether every match takes its role from somewhere else.
         *
         * @return {@code true} if the rule matches types but gives none its role
         */
        public boolean shadowed() {
            return hits > 0 && effective == 0;
        }
    }

    /** Why a rule does not take effect at a type. */
    public enum Reason {
        /** The role comes from the code. */
        CODE,
        /** A single assignment takes precedence. */
        SINGLE_ENTRY,
        /** A rule with higher priority takes precedence. */
        SHADOWED
    }
}
