package de.kimmlingen.dddlens.adapter.out.java.api;

/**
 * Field of a type.
 */
public interface JavaField extends Annotated {

    /**
     * Returns the name.
     *
     * @return the name
     */
    String name();

    /**
     * Returns the type of the field.
     *
     * @return the type
     */
    JavaTypeRef type();

    /**
     * Tells whether the field is static.
     *
     * @return {@code true} if it is
     */
    boolean isStatic();
}
