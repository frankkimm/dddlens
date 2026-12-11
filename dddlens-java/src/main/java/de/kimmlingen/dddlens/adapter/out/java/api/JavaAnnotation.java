package de.kimmlingen.dddlens.adapter.out.java.api;

import java.util.List;
import java.util.Optional;

/**
 * An annotation on a type, method, field or parameter, read from the class file without loading it.
 */
public interface JavaAnnotation {

    /**
     * Returns the binary name of the annotation type.
     *
     * @return e.g. {@code org.example.Listener}
     */
    String name();

    /**
     * Returns a text value; for an array the first element.
     *
     * @param property name of the property, e.g. {@code value}
     * @return the text; empty if the property is missing, blank or no text
     */
    Optional<String> text(String property);

    /**
     * Returns the text values of a property that holds one text or an array of texts.
     *
     * @param property name of the property
     * @return the non-blank texts in order; empty if there are none
     */
    List<String> texts(String property);

    /**
     * Returns the names of the enum constants of a property that holds one constant or an array of them.
     *
     * @param property name of the property
     * @return the constant names in order; empty if there are none
     */
    List<String> enumerations(String property);

    /**
     * Returns the binary names of the types of a property that holds one class or an array of classes.
     *
     * @param property name of the property
     * @return the type names in order; empty if there are none
     */
    List<String> types(String property);

    /**
     * Returns a nested annotation; for an array the first element.
     *
     * @param property name of the property
     * @return the annotation; empty if there is none
     */
    Optional<JavaAnnotation> nested(String property);

    /**
     * Returns the nested annotations of a property that holds an array of annotations.
     *
     * @param property name of the property
     * @return the annotations in order; empty if there are none
     */
    List<JavaAnnotation> nestedList(String property);

    /**
     * Returns the annotations on the annotation type itself, e.g. a meta annotation that marks an HTTP method.
     *
     * @return the annotations; empty if the annotation type is not on the class path
     */
    List<JavaAnnotation> metaAnnotations();
}
