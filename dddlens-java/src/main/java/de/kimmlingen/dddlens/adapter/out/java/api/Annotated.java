package de.kimmlingen.dddlens.adapter.out.java.api;

import java.util.List;
import java.util.Optional;

/**
 * An element of the code that carries annotations: type, method, field or parameter.
 */
public interface Annotated {

    /**
     * Returns the annotations declared on the element itself; inherited annotations are not included.
     *
     * @return the annotations; empty if none can be read
     */
    List<JavaAnnotation> annotations();

    /**
     * Returns an annotation by its binary name.
     *
     * @param name binary name of the annotation type
     * @return the annotation; empty if the element does not carry it
     */
    default Optional<JavaAnnotation> annotation(final String name) {
        return annotations().stream().filter(annotation -> annotation.name().equals(name)).findFirst();
    }

    /**
     * Returns the first of several annotations the element carries.
     *
     * @param names binary names, in order of preference
     * @return the annotation; empty if it carries none of them
     */
    default Optional<JavaAnnotation> annotation(final List<String> names) {
        return names.stream().map(this::annotation).flatMap(Optional::stream).findFirst();
    }

    /**
     * Tells whether the element carries one of the annotations.
     *
     * @param names binary names
     * @return {@code true} if it carries one
     */
    default boolean annotated(final String... names) {
        return annotation(List.of(names)).isPresent();
    }
}
