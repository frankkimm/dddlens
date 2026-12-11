package de.kimmlingen.dddlens.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Method declared by a type.
 *
 * @param name               method name
 * @param parameterTypes     parameter types (erasures) in declaration order
 * @param returnType         return type (erasure); {@code void} for none
 * @param calls              calls made in the method body, in order of appearance; empty if not analysed
 * @param declaredReturnType return type as written, with type arguments, e.g. {@code java.util.List<com.example.Line>}
 * @param publicMethod       {@code true} if the method is public
 * @param callLines          the source line of the first occurrence of each call; empty if the class names no lines
 */
public record MethodInfo(String name, List<TypeRef> parameterTypes, TypeRef returnType, List<CallSite> calls,
        String declaredReturnType, boolean publicMethod, Map<CallSite, Integer> callLines) {

    /**
     * Validates the components and copies the lists.
     *
     * @param name               method name
     * @param parameterTypes     parameter types; {@code null} becomes empty
     * @param returnType         return type
     * @param calls              calls; {@code null} becomes empty
     * @param declaredReturnType declared return type; {@code null} becomes the name of {@code returnType}
     * @param publicMethod       {@code true} if public
     * @param callLines          lines of the calls; {@code null} becomes empty
     */
    public MethodInfo {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(returnType, "returnType");
        parameterTypes = parameterTypes == null ? List.of() : List.copyOf(parameterTypes);
        calls = calls == null ? List.of() : List.copyOf(calls);
        declaredReturnType = declaredReturnType == null ? returnType.qualifiedName() : declaredReturnType;
        callLines = callLines == null ? Map.of() : Map.copyOf(callLines);
    }

    /**
     * Creates a method without lines of its calls.
     *
     * @param name               method name
     * @param parameterTypes     parameter types
     * @param returnType         return type
     * @param calls              calls
     * @param declaredReturnType declared return type
     * @param publicMethod       {@code true} if public
     */
    public MethodInfo(final String name, final List<TypeRef> parameterTypes, final TypeRef returnType,
            final List<CallSite> calls, final String declaredReturnType, final boolean publicMethod) {
        this(name, parameterTypes, returnType, calls, declaredReturnType, publicMethod, null);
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

    /**
     * The source line of a call of this method.
     *
     * @param call the call
     * @return its first line; empty if the class names no lines
     */
    public Optional<Integer> lineOf(final CallSite call) {
        return Optional.ofNullable(callLines.get(call));
    }
}
