package de.kimmlingen.dddlens.adapter.out.java.api;

import java.util.List;
import java.util.Optional;

/**
 * A class, interface, enum, record or annotation type of the analysed code or the class path, read without loading
 * it. Parts that cannot be read because a type is missing from the class path are left out.
 */
public interface JavaType extends Annotated {

    /**
     * Returns the binary name.
     *
     * @return e.g. {@code org.example.Outer$Inner}
     */
    String name();

    /**
     * Returns the simple name.
     *
     * @return e.g. {@code Inner}
     */
    String simpleName();

    /**
     * Returns the package.
     *
     * @return e.g. {@code org.example}; empty for the default package
     */
    String packageName();

    /**
     * Tells whether the type is an interface (also an annotation type).
     *
     * @return {@code true} if it is
     */
    boolean isInterface();

    /**
     * Tells whether the type is abstract.
     *
     * @return {@code true} if it is
     */
    boolean isAbstract();

    /**
     * Tells whether the type is an annotation type.
     *
     * @return {@code true} if it is
     */
    boolean isAnnotation();

    /**
     * Tells whether the type is an enum.
     *
     * @return {@code true} if it is
     */
    boolean isEnum();

    /**
     * Tells whether the type is a record.
     *
     * @return {@code true} if it is
     */
    boolean isRecord();

    /**
     * Returns the methods the type declares itself.
     *
     * @return the methods in declaration order
     */
    List<JavaMethod> methods();

    /**
     * Returns the instance fields of the type and of its own superclasses, in declaration order from the top.
     *
     * @return the fields
     */
    List<JavaField> instanceFields();

    /**
     * Returns the static fields the type declares itself.
     *
     * @return the fields
     */
    List<JavaField> staticFields();

    /**
     * Returns the interfaces the type implements or extends directly.
     *
     * @return the interfaces with their type arguments
     */
    List<JavaTypeRef> interfaces();

    /**
     * Returns the direct superclass.
     *
     * @return the superclass; empty for interfaces and for {@code Object}
     */
    Optional<JavaTypeRef> superclass();
}
