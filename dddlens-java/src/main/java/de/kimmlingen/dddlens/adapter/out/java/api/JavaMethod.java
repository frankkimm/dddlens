package de.kimmlingen.dddlens.adapter.out.java.api;

import java.util.List;

/**
 * Method of a type: no constructor, no method the compiler made (synthetic or bridge).
 */
public interface JavaMethod extends Annotated {

    /**
     * Returns the name.
     *
     * @return the name
     */
    String name();

    /**
     * Returns the parameters.
     *
     * @return the parameters in order
     */
    List<JavaParameter> parameters();

    /**
     * Returns the result type.
     *
     * @return the type; {@code void} for none
     */
    JavaTypeRef returnType();

    /**
     * Tells whether the method is public.
     *
     * @return {@code true} if it is
     */
    boolean isPublic();

    /**
     * Tells whether the method is static.
     *
     * @return {@code true} if it is
     */
    boolean isStatic();

    /**
     * Tells whether the method is private.
     *
     * @return {@code true} if it is
     */
    boolean isPrivate();

    /**
     * Returns the signature: name and erased parameter types, the same for the method and the methods it overrides
     * or implements.
     *
     * @return e.g. {@code find(Ljava/lang/String;)}
     */
    String signature();

    /**
     * Returns the first line of the method in its source file, as the class file names it.
     *
     * @return the line; 0 if unknown
     */
    default int line() {
        return 0;
    }

}
