package de.kimmlingen.dddlens.adapter.out.java.api;

import java.util.List;

/**
 * Use of a type with its type arguments, e.g. the type of a field, parameter or result, or a supertype.
 */
public interface JavaTypeRef {

    /**
     * Returns the binary name of the erased type.
     *
     * @return e.g. {@code java.util.List}; {@code void} for none
     */
    String name();

    /**
     * Returns the type arguments.
     *
     * @return the arguments in order; empty for a raw or non-generic type
     */
    List<JavaTypeRef> arguments();

    /**
     * Writes the type in short form as dddlens shows declared types, e.g. {@code List<Order>}.
     *
     * @return the text
     */
    String render();

    /**
     * Tells whether the type is a simple value whose meaning only a name tells: a primitive or a type of
     * {@code java.lang}, {@code java.time} or {@code java.math}, or a {@code UUID}.
     *
     * @return {@code true} for a simple value
     */
    boolean basic();
}
