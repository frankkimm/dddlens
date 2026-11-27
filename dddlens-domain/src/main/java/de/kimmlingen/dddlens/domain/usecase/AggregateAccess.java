package de.kimmlingen.dddlens.domain.usecase;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Objects;

/**
 * An aggregate a use case touches and how.
 *
 * @param aggregate the aggregate root
 * @param access    reading or writing
 */
public record AggregateAccess(TypeRef aggregate, AccessKind access) {

    /**
     * Validates the components.
     *
     * @param aggregate aggregate; required
     * @param access    access; required
     */
    public AggregateAccess {
        Objects.requireNonNull(aggregate, "aggregate");
        Objects.requireNonNull(access, "access");
    }
}
