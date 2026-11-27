package de.kimmlingen.dddlens.domain.usecase;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Objects;

/**
 * A point where the chain of a use case cannot be followed further.
 *
 * @param at     the type where the chain ends
 * @param reason why
 */
public record OpenEnd(TypeRef at, OpenEndReason reason) {

    /**
     * Validates the components.
     *
     * @param at     type; required
     * @param reason reason; required
     */
    public OpenEnd {
        Objects.requireNonNull(at, "at");
        Objects.requireNonNull(reason, "reason");
    }
}
