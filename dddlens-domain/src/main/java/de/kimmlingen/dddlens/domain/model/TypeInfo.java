package de.kimmlingen.dddlens.domain.model;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Structural facts about a type, independent of any role.
 *
 * @param type               the type
 * @param kind               kind of type
 * @param supertypes         direct superclass (unless {@code Object}) and directly implemented interfaces (erasures)
 * @param supertypeArguments type arguments of parameterized direct supertypes, e.g. {@code Repository -> [OrderId,
 *                           Order]}
 * @param fields             instance fields in declaration order
 * @param methods            declared methods in declaration order
 * @param annotations        annotation types present on the type
 * @param origin             class directory or archive the type was read from
 * @param enumConstants      names of the enum constants in declaration order; empty for other kinds
 */
public record TypeInfo(TypeRef type, TypeKind kind, SortedSet<TypeRef> supertypes,
        SortedMap<TypeRef, List<TypeRef>> supertypeArguments, List<FieldInfo> fields, List<MethodInfo> methods,
        SortedSet<TypeRef> annotations, String origin, List<String> enumConstants) {

    /**
     * Validates the components and makes all collections unmodifiable.
     *
     * @param type               the type
     * @param kind               kind of type
     * @param supertypes         direct supertypes; {@code null} becomes empty
     * @param supertypeArguments type arguments of parameterized supertypes; {@code null} becomes empty
     * @param fields             instance fields; {@code null} becomes empty
     * @param methods            declared methods; {@code null} becomes empty
     * @param annotations        annotation types; {@code null} becomes empty
     * @param origin             origin; {@code null} becomes empty
     * @param enumConstants      enum constants; {@code null} becomes empty
     */
    public TypeInfo {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(kind, "kind");
        supertypes = Collections.unmodifiableSortedSet(supertypes == null ? new TreeSet<>() : new TreeSet<>(supertypes));
        final SortedMap<TypeRef, List<TypeRef>> arguments = new TreeMap<>();
        if (supertypeArguments != null) {
            supertypeArguments.forEach((key, value) -> arguments.put(key, List.copyOf(value)));
        }
        supertypeArguments = Collections.unmodifiableSortedMap(arguments);
        fields = fields == null ? List.of() : List.copyOf(fields);
        methods = methods == null ? List.of() : List.copyOf(methods);
        annotations = Collections.unmodifiableSortedSet(
            annotations == null ? new TreeSet<>() : new TreeSet<>(annotations));
        origin = origin == null ? "" : origin;
        enumConstants = enumConstants == null ? List.of() : List.copyOf(enumConstants);
    }

    /**
     * Creates type information without enum constants.
     *
     * @param type               the type
     * @param kind               kind of type
     * @param supertypes         direct supertypes
     * @param supertypeArguments type arguments of parameterized supertypes
     * @param fields             instance fields
     * @param methods            declared methods
     * @param annotations        annotation types
     * @param origin             origin
     */
    public TypeInfo(final TypeRef type, final TypeKind kind, final SortedSet<TypeRef> supertypes,
            final SortedMap<TypeRef, List<TypeRef>> supertypeArguments, final List<FieldInfo> fields,
            final List<MethodInfo> methods, final SortedSet<TypeRef> annotations, final String origin) {
        this(type, kind, supertypes, supertypeArguments, fields, methods, annotations, origin, null);
    }

    /**
     * Creates type information with only kind and supertypes, e.g. for tests.
     *
     * @param type       the type
     * @param kind       kind of type
     * @param supertypes direct supertypes
     * @return the type information
     */
    public static TypeInfo of(final TypeRef type, final TypeKind kind, final TypeRef... supertypes) {
        return new TypeInfo(type, kind, new TreeSet<>(List.of(supertypes)), null, List.of(), List.of(), null, null);
    }

    /**
     * Returns a copy with the given fields.
     *
     * @param newFields the fields
     * @return the copy
     */
    public TypeInfo withFields(final List<FieldInfo> newFields) {
        return new TypeInfo(type, kind, supertypes, supertypeArguments, newFields, methods, annotations, origin,
            enumConstants);
    }

    /**
     * Returns the field with the given name.
     *
     * @param name field name
     * @return the field or {@code null}
     */
    public FieldInfo field(final String name) {
        return fields.stream().filter(field -> field.name().equals(name)).findFirst().orElse(null);
    }
}
