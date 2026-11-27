package de.kimmlingen.dddlens.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * Method declared by a type.
 *
 * @param name               method name
 * @param parameterTypes     parameter types (erasures) in declaration order
 * @param returnType         return type (erasure); {@code void} for none
 * @param calls              calls made in the method body, in order of appearance; empty if not analysed
 * @param declaredReturnType return type as written, with type arguments, e.g. {@code java.util.List<com.example.Line>}
 * @param publicMethod       {@code true} if the method is public
 */
public record MethodInfo(String name, List<TypeRef> parameterTypes, TypeRef returnType, List<CallSite> calls,
        String declaredReturnType, boolean publicMethod) {

    /**
     * Validates the components and copies the lists.
     *
     * @param name               method name
     * @param parameterTypes     parameter types; {@code null} becomes empty
     * @param returnType         return type
     * @param calls              calls; {@code null} becomes empty
     * @param declaredReturnType declared return type; {@code null} becomes the name of {@code returnType}
     * @param publicMethod       {@code true} if public
     */
    public MethodInfo {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(returnType, "returnType");
        parameterTypes = parameterTypes == null ? List.of() : List.copyOf(parameterTypes);
        calls = calls == null ? List.of() : List.copyOf(calls);
        declaredReturnType = declaredReturnType == null ? returnType.qualifiedName() : declaredReturnType;
    }

    /**
     * Creates a method whose declared return type is its return type.
     *
     * @param name           method name
     * @param parameterTypes parameter types
     * @param returnType     return type
     * @param calls          calls
     */
    public MethodInfo(final String name, final List<TypeRef> parameterTypes, final TypeRef returnType,
            final List<CallSite> calls) {
        this(name, parameterTypes, returnType, calls, null, true);
    }

    /**
     * Creates a public method.
     *
     * @param name               method name
     * @param parameterTypes     parameter types
     * @param returnType         return type
     * @param calls              calls
     * @param declaredReturnType declared return type
     */
    public MethodInfo(final String name, final List<TypeRef> parameterTypes, final TypeRef returnType,
            final List<CallSite> calls, final String declaredReturnType) {
        this(name, parameterTypes, returnType, calls, declaredReturnType, true);
    }
}
