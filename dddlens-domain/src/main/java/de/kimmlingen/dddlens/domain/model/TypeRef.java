package de.kimmlingen.dddlens.domain.model;

import java.util.Objects;

/**
 * Fully qualified name of a type. Value object and natural sort key of all model collections.
 *
 * @param qualifiedName fully qualified binary name, e.g. {@code com.example.Order} or {@code com.example.Order$Line}
 */
public record TypeRef(String qualifiedName) implements Comparable<TypeRef> {

    /**
     * Validates the name.
     *
     * @param qualifiedName fully qualified binary name; must not be blank
     */
    public TypeRef {
        Objects.requireNonNull(qualifiedName, "qualifiedName");
        if (qualifiedName.isBlank()) {
            throw new IllegalArgumentException("qualifiedName must not be blank");
        }
    }

    /**
     * Creates a reference.
     *
     * @param qualifiedName fully qualified binary name
     * @return the reference
     */
    public static TypeRef of(final String qualifiedName) {
        return new TypeRef(qualifiedName);
    }

    /**
     * Returns the simple name; nested types keep their enclosing type, e.g. {@code Order$Line} becomes {@code Order.Line}.
     *
     * @return the simple name
     */
    public String simpleName() {
        final int dot = qualifiedName.lastIndexOf('.');
        return qualifiedName.substring(dot + 1).replace('$', '.');
    }

    /**
     * Returns the package name or an empty string for the default package.
     *
     * @return the package name
     */
    public String packageName() {
        final int dot = qualifiedName.lastIndexOf('.');
        return dot < 0 ? "" : qualifiedName.substring(0, dot);
    }

    /**
     * Tells whether this is a nested type.
     *
     * @return {@code true} for nested types
     */
    public boolean isNested() {
        return qualifiedName.substring(qualifiedName.lastIndexOf('.') + 1).contains("$");
    }

    @Override
    public int compareTo(final TypeRef other) {
        return qualifiedName.compareTo(other.qualifiedName);
    }

    @Override
    public String toString() {
        return qualifiedName;
    }
}
