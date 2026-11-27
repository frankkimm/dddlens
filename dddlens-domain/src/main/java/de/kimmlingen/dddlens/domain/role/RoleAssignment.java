package de.kimmlingen.dddlens.domain.role;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Comparator;
import java.util.Objects;

/**
 * Assignment of a role to a type, with its source.
 *
 * @param type    the type
 * @param role    the role
 * @param details additional data
 * @param source  origin of the assignment
 */
public record RoleAssignment(TypeRef type, Role role, RoleDetails details, RoleSource source)
        implements Comparable<RoleAssignment> {

    private static final Comparator<RoleAssignment> ORDER = Comparator.comparing(RoleAssignment::type)
        .thenComparing(RoleAssignment::source)
        .thenComparing(RoleAssignment::role);

    /**
     * Validates the components.
     *
     * @param type    the type
     * @param role    the role
     * @param details additional data; {@code null} becomes {@link RoleDetails#none()}
     * @param source  origin
     */
    public RoleAssignment {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(source, "source");
        details = details == null ? RoleDetails.none() : details;
    }

    /**
     * Creates an assignment without details.
     *
     * @param type   the type
     * @param role   the role
     * @param source origin
     * @return the assignment
     */
    public static RoleAssignment of(final TypeRef type, final Role role, final RoleSource source) {
        return new RoleAssignment(type, role, RoleDetails.none(), source);
    }

    /**
     * Returns a copy with other details.
     *
     * @param newDetails the details
     * @return the copy
     */
    public RoleAssignment withDetails(final RoleDetails newDetails) {
        return new RoleAssignment(type, role, newDetails, source);
    }

    @Override
    public int compareTo(final RoleAssignment other) {
        return ORDER.compare(this, other);
    }
}
