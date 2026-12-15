package de.kimmlingen.dddlens.domain.adapter;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Comparator;
import java.util.Objects;

/**
 * Class whose interface could not be recognised because a type was missing when its sources were compiled: a type of
 * a framework, e.g. the annotation {@code @RestController}, or a supertype of an inbound adapter that carries its
 * interface, e.g. an interface generated from a description of interfaces.
 *
 * @param type        the class
 * @param missingType name of the missing type as the compiler reported it or as the source names it
 * @param reason      why the missing type hides the interface
 */
public record UnresolvedInterface(TypeRef type, String missingType, Reason reason)
        implements Comparable<UnresolvedInterface> {

    /** Why a missing type hides the interface of a class. */
    public enum Reason {
        /** A type of a framework dddlens recognises interfaces by is missing. */
        FRAMEWORK_TYPE,
        /** An inbound adapter extends or implements a missing type directly, which may declare its interface. */
        MISSING_SUPERTYPE
    }

    private static final Comparator<UnresolvedInterface> ORDER = Comparator.comparing(UnresolvedInterface::type)
        .thenComparing(UnresolvedInterface::missingType);

    /**
     * Validates the components.
     *
     * @param type        the class
     * @param missingType missing type, not blank
     * @param reason      the reason; {@code null} becomes {@link Reason#FRAMEWORK_TYPE}
     */
    public UnresolvedInterface {
        Objects.requireNonNull(type, "type");
        reason = reason == null ? Reason.FRAMEWORK_TYPE : reason;
        if (missingType == null || missingType.isBlank()) {
            throw new IllegalArgumentException("an unresolved interface names the missing type");
        }
    }

    /**
     * Creates the entry for a missing type of a framework.
     *
     * @param type        the class
     * @param missingType missing type, not blank
     */
    public UnresolvedInterface(final TypeRef type, final String missingType) {
        this(type, missingType, Reason.FRAMEWORK_TYPE);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public int compareTo(final UnresolvedInterface other) {
        return ORDER.compare(this, other);
    }
}
