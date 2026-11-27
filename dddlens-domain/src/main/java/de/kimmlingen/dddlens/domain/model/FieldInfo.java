package de.kimmlingen.dddlens.domain.model;

import java.util.Collections;
import java.util.Objects;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Instance field of a type.
 *
 * @param name         field name
 * @param type         declared type (erasure); for collections and optionals the element type
 * @param cardinality  cardinality derived from the declared type
 * @param declaredType declared type as written, with type arguments, e.g. {@code java.util.List<com.example.Line>}
 * @param annotations  annotations of the field with their attributes as text, e.g. {@code cascade -> ALL}; enum
 *                     arrays are written as names separated by commas
 */
public record FieldInfo(String name, TypeRef type, Cardinality cardinality, String declaredType,
        SortedMap<TypeRef, SortedMap<String, String>> annotations) {

    /**
     * Validates the components.
     *
     * @param name         field name; must not be blank
     * @param type         declared or element type
     * @param cardinality  cardinality
     * @param declaredType declared type; {@code null} becomes the name of {@code type}
     * @param annotations  {@code null} becomes empty
     */
    public FieldInfo {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(cardinality, "cardinality");
        declaredType = declaredType == null ? type.qualifiedName() : declaredType;
        final SortedMap<TypeRef, SortedMap<String, String>> copy = new TreeMap<>();
        if (annotations != null) {
            annotations.forEach((annotation, attributes) -> copy.put(annotation, Collections.unmodifiableSortedMap(
                new TreeMap<>(attributes == null ? java.util.Map.of() : attributes))));
        }
        annotations = Collections.unmodifiableSortedMap(copy);
    }

    /**
     * Creates a field without annotations.
     *
     * @param name         field name
     * @param type         declared or element type
     * @param cardinality  cardinality
     * @param declaredType declared type; {@code null} becomes the name of {@code type}
     */
    public FieldInfo(final String name, final TypeRef type, final Cardinality cardinality,
            final String declaredType) {
        this(name, type, cardinality, declaredType, null);
    }

    /**
     * Creates a field whose declared type is its type.
     *
     * @param name        field name
     * @param type        type
     * @param cardinality cardinality
     */
    public FieldInfo(final String name, final TypeRef type, final Cardinality cardinality) {
        this(name, type, cardinality, null);
    }

    /**
     * Tells whether the field carries an annotation.
     *
     * @param annotation qualified name of the annotation
     * @return {@code true} if present
     */
    public boolean annotated(final String annotation) {
        return annotations.containsKey(TypeRef.of(annotation));
    }

    /**
     * Copies the field with annotations.
     *
     * @param newAnnotations the annotations with their attributes
     * @return the copy
     */
    public FieldInfo withAnnotations(final SortedMap<TypeRef, SortedMap<String, String>> newAnnotations) {
        return new FieldInfo(name, type, cardinality, declaredType, newAnnotations);
    }
}
