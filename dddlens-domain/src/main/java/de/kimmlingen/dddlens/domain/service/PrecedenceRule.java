package de.kimmlingen.dddlens.domain.service;

import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleFamily;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Resolves competing role assignments per type and role family.
 *
 * <p>
 * Precedence, highest first: DLC marker, jMolecules, YAML single assignment, YAML pattern rule (by descending
 * priority), heuristic. The configuration only fills gaps; it never overrides the code. Every disagreement between
 * code and configuration becomes a {@link FindingCategory#CONFLICT_CODE_YAML} finding; pattern rules of the same
 * highest priority with different roles become {@link FindingCategory#AMBIGUOUS_RULES}.
 * </p>
 */
public final class PrecedenceRule {

    /**
     * Result of the resolution.
     *
     * @param roles    effective roles per type, sorted by type
     * @param findings conflicts and ambiguities
     */
    public record Resolution(SortedMap<TypeRef, ResolvedRoles> roles, List<Finding> findings) {

        /**
         * Makes the collections unmodifiable.
         *
         * @param roles    effective roles
         * @param findings findings
         */
        public Resolution {
            roles = Collections.unmodifiableSortedMap(new TreeMap<>(roles));
            findings = List.copyOf(findings);
        }
    }

    /**
     * Resolves all assignments.
     *
     * @param assignments assignments from all sources
     * @return effective roles and findings
     */
    public Resolution resolve(final Collection<RoleAssignment> assignments) {
        final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>();
        final List<Finding> findings = new ArrayList<>();
        final Map<TypeRef, List<RoleAssignment>> byType = assignments.stream()
            .collect(Collectors.groupingBy(RoleAssignment::type, TreeMap::new, Collectors.toList()));
        byType.forEach((type, typeAssignments) -> {
            final ResolvedRole ddd = resolveFamily(type, typeAssignments, RoleFamily.DDD, findings);
            final ResolvedRole hexagonal = resolveFamily(type, typeAssignments, RoleFamily.HEXAGONAL, findings);
            roles.put(type, new ResolvedRoles(ddd, hexagonal));
        });
        return new Resolution(roles, findings);
    }

    private static ResolvedRole resolveFamily(final TypeRef type, final List<RoleAssignment> assignments,
            final RoleFamily family, final List<Finding> findings) {
        final List<RoleAssignment> candidates = assignments.stream()
            .filter(assignment -> assignment.role().family() == family)
            .sorted()
            .toList();
        if (candidates.isEmpty()) {
            return null;
        }
        final RoleAssignment winner = candidates.getFirst();
        final List<RoleAssignment> overruled = candidates.subList(1, candidates.size());
        checkAmbiguousRules(type, winner, overruled, findings);
        checkCodeConflict(type, winner, overruled, findings);
        return new ResolvedRole(winner, overruled);
    }

    private static void checkAmbiguousRules(final TypeRef type, final RoleAssignment winner,
            final List<RoleAssignment> overruled, final List<Finding> findings) {
        if (winner.source().kind() != RoleSourceKind.YAML_RULE) {
            return;
        }
        final List<RoleAssignment> tied = overruled.stream()
            .filter(other -> other.source().samePrecedenceAs(winner.source()) && other.role() != winner.role())
            .toList();
        if (!tied.isEmpty()) {
            final String rules = java.util.stream.Stream.concat(java.util.stream.Stream.of(winner), tied.stream())
                .map(assignment -> assignment.source().ref() + " -> " + assignment.role())
                .collect(Collectors.joining(", "));
            findings.add(Finding.of(FindingCategory.AMBIGUOUS_RULES, type, type.qualifiedName(), rules));
        }
    }

    private static void checkCodeConflict(final TypeRef type, final RoleAssignment winner,
            final List<RoleAssignment> overruled, final List<Finding> findings) {
        if (!winner.source().kind().isCode()) {
            return;
        }
        // Only the best configuration entry counts: lower ranked entries are already overruled by the configuration.
        overruled.stream()
            .filter(other -> !other.source().kind().isCode())
            .findFirst()
            .filter(other -> other.role() != winner.role())
            .ifPresent(other -> findings.add(Finding.of(FindingCategory.CONFLICT_CODE_YAML, type,
                type.qualifiedName(), winner.role().name(), winner.source().toString(), other.role().name(),
                other.source().toString())));
    }
}
