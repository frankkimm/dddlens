package de.kimmlingen.dddlens.domain.adapter;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.List;
import java.util.Objects;

/**
 * Own types a method of the application serialises, e.g. into the text of a message it stores in a table before
 * another use case sends it.
 *
 * @param type     the class
 * @param method   name of the method
 * @param messages the serialised own types, in order of the calls
 */
public record Serialization(TypeRef type, String method, List<TypeRef> messages)
        implements Comparable<Serialization> {

    /**
     * Validates the components and copies the types.
     *
     * @param type     class; required
     * @param method   method; required
     * @param messages types; {@code null} becomes empty
     */
    public Serialization {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(method, "method");
        messages = messages == null ? List.of() : List.copyOf(messages);
    }

    @Override
    public int compareTo(final Serialization other) {
        final int byType = type.compareTo(other.type);
        return byType != 0 ? byType : method.compareTo(other.method);
    }
}
