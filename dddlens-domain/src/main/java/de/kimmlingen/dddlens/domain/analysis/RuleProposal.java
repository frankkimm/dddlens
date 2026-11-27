package de.kimmlingen.dddlens.domain.analysis;

import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * Proposed pattern rule of the configuration.
 *
 * @param id             identifier, unique within the proposal, e.g. {@code use-cases}
 * @param packagePattern package pattern relative to the base package, e.g. {@code application.port.in..}
 * @param kind           kind of the matched types, {@code null} for any
 * @param nameSuffix     ending of the simple name, {@code null} for any
 * @param supertype      common supertype, {@code null} for any
 * @param roles          the roles, ordered DDD first; empty means the matched types are ignored
 * @param query          {@code true} if the matched commands are queries
 * @param priority       priority of the rule: {@code 0}, {@code 10}, {@code 20} …
 * @param matches        the types the rule matches, at least two
 * @param evidence       signs that all matched types share
 * @param confidence     lowest confidence of the matched types
 * @param comment        short text for the file, empty for none
 */
public record RuleProposal(String id, String packagePattern, TypeKind kind, String nameSuffix, TypeRef supertype,
        List<Role> roles, boolean query, int priority, SortedSet<TypeRef> matches, List<Evidence> evidence,
        Confidence confidence, String comment) {

    /**
     * Validates the rule.
     *
     * @param id             not blank
     * @param packagePattern not blank
     * @param kind           any
     * @param nameSuffix     {@code null} or not blank
     * @param supertype      any
     * @param roles          at most one role per family; {@code null} becomes empty (ignore)
     * @param query          any
     * @param priority       not negative
     * @param matches        at least two types
     * @param evidence       {@code null} becomes empty; sorted
     * @param confidence     not {@code null}
     * @param comment        {@code null} becomes empty
     */
    public RuleProposal {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(packagePattern, "packagePattern");
        Objects.requireNonNull(confidence, "confidence");
        if (id.isBlank() || packagePattern.isBlank()) {
            throw new IllegalArgumentException("a rule needs an id and a package pattern");
        }
        if (nameSuffix != null && nameSuffix.isBlank()) {
            throw new IllegalArgumentException("a name suffix must not be blank: " + id);
        }
        if (priority < 0) {
            throw new IllegalArgumentException("priority must not be negative: " + id);
        }
        roles = RoleCandidate.sortedRoles(roles, id);
        if (matches == null || matches.size() < 2) {
            throw new IllegalArgumentException("a rule must match at least two types: " + id);
        }
        matches = Collections.unmodifiableSortedSet(new TreeSet<>(matches));
        evidence = evidence == null ? List.of() : evidence.stream().distinct().sorted().toList();
        comment = comment == null ? "" : comment;
    }

    /**
     * Tells whether the rule ignores its types.
     *
     * @return {@code true} without roles
     */
    public boolean ignore() {
        return roles.isEmpty();
    }

    /**
     * Section of the configuration the rule belongs to.
     *
     * @return the section
     */
    public RuleSection section() {
        return RuleSection.of(roles, kind);
    }

    /**
     * Describes the pattern in one line, e.g. {@code application.port.in.. interface *UseCase}.
     *
     * @return package, kind, name ending and supertype
     */
    public String pattern() {
        final List<String> parts = new ArrayList<>(List.of(packagePattern));
        if (kind != null) {
            parts.add(kind.name().toLowerCase(java.util.Locale.ROOT).replace('_', ' '));
        }
        if (nameSuffix != null) {
            parts.add("*" + nameSuffix);
        }
        if (supertype != null) {
            parts.add("extends " + supertype.simpleName());
        }
        return String.join(" ", parts);
    }

    /**
     * Copies the rule with another identifier.
     *
     * @param newId the identifier
     * @return the copy
     */
    public RuleProposal withId(final String newId) {
        return new RuleProposal(newId, packagePattern, kind, nameSuffix, supertype, roles, query, priority, matches,
            evidence, confidence, comment);
    }

    /**
     * Copies the rule with another priority.
     *
     * @param newPriority the priority
     * @return the copy
     */
    public RuleProposal withPriority(final int newPriority) {
        return new RuleProposal(id, packagePattern, kind, nameSuffix, supertype, roles, query, newPriority, matches,
            evidence, confidence, comment);
    }

    /**
     * Copies the rule with another comment.
     *
     * @param newComment the comment
     * @return the copy
     */
    public RuleProposal withComment(final String newComment) {
        return new RuleProposal(id, packagePattern, kind, nameSuffix, supertype, roles, query, priority, matches,
            evidence, confidence, newComment);
    }
}
