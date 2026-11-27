package de.kimmlingen.dddlens.domain.analysis;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Objects;

/**
 * A type whose effective roles differ between the existing configuration and the proposal.
 *
 * @param type     the type
 * @param existing roles with the existing configuration
 * @param proposed roles with the proposal
 */
public record RoleDeviation(TypeRef type, ComparedRoles existing, ComparedRoles proposed) {

    /**
     * Validates the deviation.
     *
     * @param type     not {@code null}
     * @param existing not {@code null}
     * @param proposed not {@code null}, different from the existing roles
     */
    public RoleDeviation {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(existing, "existing");
        Objects.requireNonNull(proposed, "proposed");
        if (existing.agreesWith(proposed)) {
            throw new IllegalArgumentException("no deviation: " + type);
        }
    }
}
