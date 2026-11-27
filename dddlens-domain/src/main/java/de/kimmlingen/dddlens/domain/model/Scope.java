package de.kimmlingen.dddlens.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Packages whose types must have a role, and packages and types that are never assigned or reported.
 *
 * @param packages        packages in scope
 * @param ignorePackages  packages excluded from scope
 * @param ignoreTypes     single types excluded from scope
 */
public record Scope(List<PackagePattern> packages, List<PackagePattern> ignorePackages, Set<TypeRef> ignoreTypes) {

    /**
     * Copies the collections.
     *
     * @param packages       packages in scope; {@code null} becomes empty
     * @param ignorePackages excluded packages; {@code null} becomes empty
     * @param ignoreTypes    excluded types; {@code null} becomes empty
     */
    public Scope {
        packages = packages == null ? List.of() : List.copyOf(packages);
        ignorePackages = ignorePackages == null ? List.of() : List.copyOf(ignorePackages);
        ignoreTypes = ignoreTypes == null ? Set.of() : Set.copyOf(ignoreTypes);
    }

    /**
     * Scope without any package; nothing must have a role.
     *
     * @return the empty scope
     */
    public static Scope empty() {
        return new Scope(List.of(), List.of(), Set.of());
    }

    /**
     * Tells whether a type is ignored.
     *
     * @param type the type
     * @return {@code true} if the type or its package is ignored
     */
    public boolean isIgnored(final TypeRef type) {
        Objects.requireNonNull(type, "type");
        return ignoreTypes.contains(type)
            || ignorePackages.stream().anyMatch(pattern -> pattern.matches(type.packageName()));
    }

    /**
     * Tells whether a type must have a role.
     *
     * @param type the type
     * @return {@code true} if the type is in scope and not ignored
     */
    public boolean requiresRole(final TypeRef type) {
        return !isIgnored(type) && packages.stream().anyMatch(pattern -> pattern.matches(type.packageName()));
    }
}
