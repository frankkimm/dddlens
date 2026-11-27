package de.kimmlingen.dddlens.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * Method call found in the body of a method. Two calls are equal when they call a method of the same name on the same
 * type; the parameter types only tell which overload is called.
 *
 * @param owner          type declaring the called method
 * @param method         name of the called method
 * @param parameterTypes erased parameter types of the called method; {@code null} when unknown, e.g. from sources
 */
public record CallSite(TypeRef owner, String method, List<TypeRef> parameterTypes) implements Comparable<CallSite> {

    /**
     * Validates the components and copies the parameter types.
     *
     * @param owner          type declaring the called method
     * @param method         name of the called method
     * @param parameterTypes erased parameter types or {@code null}
     */
    public CallSite {
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(method, "method");
        parameterTypes = parameterTypes == null ? null : List.copyOf(parameterTypes);
    }

    /**
     * Creates a call whose parameter types are unknown.
     *
     * @param owner  type declaring the called method
     * @param method name of the called method
     */
    public CallSite(final TypeRef owner, final String method) {
        this(owner, method, null);
    }

    /**
     * Checks whether this call may call a method: the same name and, when known, the same parameter types.
     *
     * @param called the method
     * @return {@code true} if it may be the called method
     */
    public boolean calls(final MethodInfo called) {
        if (!method.equals(called.name())) {
            return false;
        }
        return parameterTypes == null || parameterTypes.stream().map(TypeRef::qualifiedName).toList()
            .equals(called.parameterTypes().stream().map(TypeRef::qualifiedName).toList());
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public boolean equals(final Object other) {
        return other instanceof CallSite call && owner.equals(call.owner) && method.equals(call.method);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public int hashCode() {
        return Objects.hash(owner, method);
    }

    @Override
    public int compareTo(final CallSite other) {
        final int byOwner = owner.compareTo(other.owner);
        return byOwner != 0 ? byOwner : method.compareTo(other.method);
    }
}
