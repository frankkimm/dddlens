package de.kimmlingen.dddlens.domain.analysis;

/**
 * Kind of a sign that speaks for a role. Structural signs are strong, signs from the name or the kind of the type are
 * medium, the package alone is weak.
 */
public enum EvidenceKind {

    /** An annotation on the type, e.g. a persistence or web annotation. */
    ANNOTATION(true),

    /** A supertype, e.g. a framework repository interface. */
    SUPERTYPE(true),

    /** The methods of the type or of the types that use it, e.g. a port that loads and saves the type. */
    SIGNATURE(true),

    /** A dependency of the type, e.g. a field of the type of an inbound port. */
    DEPENDENCY(true),

    /** The ending of the simple name, e.g. {@code UseCase}. */
    NAME_SUFFIX(false),

    /** The kind of the type, e.g. record or interface. */
    TYPE_KIND(false),

    /** The package of the type. */
    PACKAGE(false),

    /** The name of the Maven module of the type, e.g. {@code order-adapter-web}. */
    MODULE_NAME(false),

    /** The libraries of the Maven module of the type, e.g. a web framework, or none in a module all others use. */
    MODULE_LIBRARY(true);

    private final boolean strong;

    EvidenceKind(final boolean strong) {
        this.strong = strong;
    }

    /**
     * Tells whether the sign is structural and therefore strong.
     *
     * @return {@code true} for annotation, supertype, signature and dependency
     */
    public boolean strong() {
        return strong;
    }
}
