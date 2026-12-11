package de.kimmlingen.dddlens.domain.context;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Objects;

/**
 * The part a type belongs to and why.
 *
 * @param type      the type
 * @param partition name of the part
 * @param basis     on what the assignment rests
 * @param via       the aggregate, module or package pattern it rests on; {@code null} for a class or the implicit
 *                  part
 */
public record PartitionAssignment(TypeRef type, String partition, Basis basis, String via) {

    /**
     * On what an assignment rests, in order of precedence.
     */
    public enum Basis {

        /** The type is named under {@code classes}. */
        CLASS,

        /** The type belongs to the frame or the use cases of a named aggregate. */
        AGGREGATE,

        /** The type stems from a named Maven module. */
        MODULE,

        /** The package of the type matches a pattern. */
        PACKAGE,

        /** The type uses types of this part only (convention {@code partitionDerivation}). */
        DERIVED,

        /** The type uses types of several parts and returns types of this one (convention
         *  {@code partitionDerivation}). */
        RETURN,

        /** The type uses types of several parts, and its name starts with the aggregate or the name of this one
         *  (convention {@code partitionDerivation}). */
        NAME,

        /** The application declares no parts; every type belongs to the implicit one. */
        IMPLICIT
    }

    /**
     * Validates the components.
     *
     * @param type      not {@code null}
     * @param partition not {@code null}
     * @param basis     not {@code null}
     * @param via       aggregate, pattern or {@code null}
     */
    public PartitionAssignment {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(partition, "partition");
        Objects.requireNonNull(basis, "basis");
    }
}
