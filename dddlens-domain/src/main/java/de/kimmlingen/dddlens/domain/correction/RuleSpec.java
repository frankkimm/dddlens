package de.kimmlingen.dddlens.domain.correction;

import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.List;

/**
 * A pattern rule as the user enters it: which types it matches and which roles it gives them.
 *
 * @param id         identifier; {@code null} if the rule has none
 * @param pattern    package pattern relative to the base package, e.g. {@code domain..}
 * @param kind       kind of the matched types; {@code null} for every kind
 * @param nameSuffix suffix of the simple name; {@code null} for every name
 * @param supertype  supertype the matched types extend or implement; {@code null} for none
 * @param roles      roles it gives; empty if it excludes the types
 * @param priority   priority, higher wins among rules
 * @param query      {@code true} if matching domain commands are queries
 * @param ignore     {@code true} if it excludes the types ({@code role: IGNORE})
 */
public record RuleSpec(String id, String pattern, TypeKind kind, String nameSuffix, String supertype, List<Role> roles,
        int priority, boolean query, boolean ignore) {

    /**
     * Copies the roles and drops empty texts.
     *
     * @param id         blank becomes {@code null}
     * @param pattern    blank becomes {@code null}
     * @param kind       any
     * @param nameSuffix blank becomes {@code null}
     * @param supertype  blank becomes {@code null}
     * @param roles      {@code null} becomes empty
     * @param priority   any
     * @param query      any
     * @param ignore     any
     */
    public RuleSpec {
        id = text(id);
        pattern = text(pattern);
        nameSuffix = text(nameSuffix);
        supertype = text(supertype);
        roles = roles == null ? List.of() : List.copyOf(roles);
    }

    private static String text(final String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
