package de.kimmlingen.dddlens.domain.adapter;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Comparator;
import java.util.Objects;

/**
 * Class whose interface could not be recognised because a type of a framework was missing when its sources were
 * compiled, e.g. the annotation {@code @RestController}.
 *
 * @param type        the class
 * @param missingType name of the missing type as the compiler reported it
 */
public record UnresolvedInterface(TypeRef type, String missingType) implements Comparable<UnresolvedInterface> {

    private static final Comparator<UnresolvedInterface> ORDER = Comparator.comparing(UnresolvedInterface::type)
        .thenComparing(UnresolvedInterface::missingType);

    /**
     * Validates the components.
     *
     * @param type        the class
     * @param missingType missing type, not blank
     */
    public UnresolvedInterface {
        Objects.requireNonNull(type, "type");
        if (missingType == null || missingType.isBlank()) {
            throw new IllegalArgumentException("an unresolved interface names the missing type");
        }
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public int compareTo(final UnresolvedInterface other) {
        return ORDER.compare(this, other);
    }
}
