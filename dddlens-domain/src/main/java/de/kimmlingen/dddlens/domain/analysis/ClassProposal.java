package de.kimmlingen.dddlens.domain.analysis;

import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import java.util.List;
import java.util.Objects;

/**
 * Proposed single assignment of the configuration.
 *
 * @param type       the type
 * @param kind       kind of the type, {@code null} if unknown
 * @param roles      the roles, ordered DDD first; empty means the type is ignored
 * @param details    details of the role
 * @param evidence   signs of the candidate, sorted
 * @param confidence confidence of the candidate
 * @param comment    short text for the file, empty for none
 */
public record ClassProposal(TypeRef type, TypeKind kind, List<Role> roles, RoleDetails details,
        List<Evidence> evidence, Confidence confidence, String comment) {

    /**
     * Validates the assignment.
     *
     * @param type       not {@code null}
     * @param kind       any
     * @param roles      at most one role per family; {@code null} becomes empty (ignore)
     * @param details    {@code null} becomes none
     * @param evidence   {@code null} becomes empty; sorted
     * @param confidence not {@code null}
     * @param comment    {@code null} becomes empty
     */
    public ClassProposal {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(confidence, "confidence");
        roles = RoleCandidate.sortedRoles(roles, type);
        details = details == null ? RoleDetails.none() : details;
        evidence = evidence == null ? List.of() : evidence.stream().distinct().sorted().toList();
        comment = comment == null ? "" : comment;
    }

    /**
     * Creates the assignment of a candidate.
     *
     * @param candidate the candidate
     * @param kind      kind of the type, {@code null} if unknown
     * @return the assignment
     */
    public static ClassProposal of(final RoleCandidate candidate, final TypeKind kind) {
        return new ClassProposal(candidate.type(), kind, candidate.roles(), candidate.details(), candidate.evidence(),
            candidate.confidence(), null);
    }

    /**
     * Tells whether the type is ignored.
     *
     * @return {@code true} without roles
     */
    public boolean ignore() {
        return roles.isEmpty();
    }

    /**
     * Section of the configuration the assignment belongs to.
     *
     * @return the section
     */
    public RuleSection section() {
        return RuleSection.of(roles, kind);
    }

    /**
     * Copies the assignment with another comment.
     *
     * @param newComment the comment
     * @return the copy
     */
    public ClassProposal withComment(final String newComment) {
        return new ClassProposal(type, kind, roles, details, evidence, confidence, newComment);
    }
}
