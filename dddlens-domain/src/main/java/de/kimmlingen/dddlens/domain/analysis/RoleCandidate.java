package de.kimmlingen.dddlens.domain.analysis;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import de.kimmlingen.dddlens.domain.role.RoleFamily;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Role an architecture profile proposes for one type, with the signs it rests on.
 *
 * @param type       the type
 * @param roles      at most one DDD role and one hexagonal role, ordered DDD first; empty means the type is to be
 *                   ignored
 * @param details    details of the role, e.g. identity field or managed aggregate
 * @param evidence   the signs, sorted, not empty
 * @param confidence how sure the profile is
 */
public record RoleCandidate(TypeRef type, List<Role> roles, RoleDetails details, List<Evidence> evidence,
        Confidence confidence) {

    private static final ConfidenceRule CONFIDENCE = new ConfidenceRule();

    /**
     * Validates the candidate and sorts roles and signs.
     *
     * @param type       not {@code null}
     * @param roles      at most one role per family; {@code null} becomes empty (ignore)
     * @param details    {@code null} becomes none
     * @param evidence   not empty
     * @param confidence not {@code null}
     */
    public RoleCandidate {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(confidence, "confidence");
        roles = sortedRoles(roles, type);
        details = details == null ? RoleDetails.none() : details;
        if (evidence == null || evidence.isEmpty()) {
            throw new IllegalArgumentException("a candidate needs at least one sign: " + type);
        }
        evidence = evidence.stream().distinct().sorted().toList();
    }

    /**
     * Creates a candidate whose confidence follows from its signs.
     *
     * @param type     the type
     * @param roles    the proposed roles, empty to ignore the type
     * @param details  details of the role
     * @param evidence the signs
     * @return the candidate
     */
    public static RoleCandidate of(final TypeRef type, final List<Role> roles, final RoleDetails details,
            final List<Evidence> evidence) {
        return new RoleCandidate(type, roles, details, evidence, CONFIDENCE.rate(evidence));
    }

    /**
     * Tells whether the type is to be ignored instead of getting a role.
     *
     * @return {@code true} without roles
     */
    public boolean ignore() {
        return roles.isEmpty();
    }

    /**
     * Tells whether the details can only be written as a single assignment, not as a pattern rule: identity,
     * identity of, value type, aggregate, read model, projections, read and write relations, diagram group.
     *
     * @return {@code true} if a rule could not carry the details
     */
    public boolean needsSingleAssignment() {
        return details.identityField() != null || details.identityOf() != null || details.valueType() != null
            || details.aggregate() != null || details.readModel() != null || !details.projectionOf().isEmpty()
            || !details.readsFrom().isEmpty() || !details.writesTo().isEmpty() || details.diagramGroup() != null;
    }

    /**
     * Restricts the candidate to the given confidence or more.
     *
     * @param minimum the minimum confidence
     * @return {@code true} if the candidate reaches it
     */
    public boolean reaches(final Confidence minimum) {
        return confidence.compareTo(minimum) >= 0;
    }

    static List<Role> sortedRoles(final List<Role> roles, final Object owner) {
        final List<Role> sorted = new ArrayList<>(roles == null ? List.of() : roles);
        sorted.sort(Comparator.comparing(Role::family).thenComparing(Comparator.naturalOrder()));
        final long ddd = sorted.stream().filter(role -> role.family() == RoleFamily.DDD).count();
        if (ddd > 1 || sorted.size() - ddd > 1) {
            throw new IllegalArgumentException("at most one DDD and one hexagonal role: " + owner + " " + sorted);
        }
        return List.copyOf(sorted);
    }
}
