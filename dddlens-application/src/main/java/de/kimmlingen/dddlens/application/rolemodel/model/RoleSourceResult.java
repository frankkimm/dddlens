package de.kimmlingen.dddlens.application.rolemodel.model;

import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import java.util.List;
import java.util.Set;

/**
 * Contribution of a role source.
 *
 * @param assignments role assignments
 * @param findings    findings of the source (e.g. orphan configuration entries, unknown markers)
 * @param ignored     types deliberately without role (never reported as unassigned)
 */
public record RoleSourceResult(List<RoleAssignment> assignments, List<Finding> findings,
        Set<TypeRef> ignored) {

    /**
     * Copies the collections.
     *
     * @param assignments assignments; {@code null} becomes empty
     * @param findings    findings; {@code null} becomes empty
     * @param ignored     ignored types; {@code null} becomes empty
     */
    public RoleSourceResult {
        assignments = assignments == null ? List.of() : List.copyOf(assignments);
        findings = findings == null ? List.of() : List.copyOf(findings);
        ignored = ignored == null ? Set.of() : Set.copyOf(ignored);
    }

    /**
     * Creates a result without ignored types.
     *
     * @param assignments assignments
     * @param findings    findings
     */
    public RoleSourceResult(final List<RoleAssignment> assignments, final List<Finding> findings) {
        this(assignments, findings, null);
    }
}
