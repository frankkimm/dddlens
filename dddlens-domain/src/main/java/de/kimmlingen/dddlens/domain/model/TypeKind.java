package de.kimmlingen.dddlens.domain.model;

/**
 * Kind of a type as found in the class file.
 */
public enum TypeKind {
    /** Concrete class. */
    CLASS,
    /** Abstract class. */
    ABSTRACT_CLASS,
    /** Interface. */
    INTERFACE,
    /** Record. */
    RECORD,
    /** Enum. */
    ENUM,
    /** Annotation type. */
    ANNOTATION
}
