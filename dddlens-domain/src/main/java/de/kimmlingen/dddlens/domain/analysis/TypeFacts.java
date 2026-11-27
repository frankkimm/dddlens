package de.kimmlingen.dddlens.domain.analysis;

import de.kimmlingen.dddlens.domain.model.FieldInfo;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.module.ModuleLayer;
import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * What the analysis knows about the types of an application: the input of the architecture profiles and of the
 * domain services of the analysis.
 *
 * @param basePackage  base package of the application, not empty
 * @param types        types of the analysed entries
 * @param dependencies type to the types it uses in fields, signatures and supertypes, restricted to the analysed
 *                     types
 * @param codeRoles    types whose role already comes from the code (markers or annotations); they get no candidate
 * @param moduleLayers the layer the Maven module of a type suggests by its name or libraries; a hint where the
 *                     package names no layer
 */
public record TypeFacts(String basePackage, SortedMap<TypeRef, TypeInfo> types,
        SortedMap<TypeRef, SortedSet<TypeRef>> dependencies, SortedSet<TypeRef> codeRoles,
        SortedMap<TypeRef, ModuleLayer> moduleLayers) {

    /** Share of the types that must lie below the base package. */
    public static final double BASE_PACKAGE_SHARE = 0.9;

    /**
     * Validates the facts and copies the collections.
     *
     * @param basePackage  not blank
     * @param types        {@code null} becomes empty
     * @param dependencies {@code null} becomes empty
     * @param codeRoles    {@code null} becomes empty
     * @param moduleLayers {@code null} becomes empty
     */
    public TypeFacts {
        Objects.requireNonNull(basePackage, "basePackage");
        if (basePackage.isBlank()) {
            throw new IllegalArgumentException("the analysis needs a base package");
        }
        types = Collections.unmodifiableSortedMap(types == null ? new TreeMap<>() : new TreeMap<>(types));
        final SortedMap<TypeRef, SortedSet<TypeRef>> copied = new TreeMap<>();
        if (dependencies != null) {
            dependencies.forEach((type, used) -> copied.put(type, Collections.unmodifiableSortedSet(
                new TreeSet<>(used))));
        }
        dependencies = Collections.unmodifiableSortedMap(copied);
        codeRoles = Collections.unmodifiableSortedSet(codeRoles == null ? new TreeSet<>() : new TreeSet<>(codeRoles));
        moduleLayers = Collections.unmodifiableSortedMap(moduleLayers == null ? new TreeMap<>()
            : new TreeMap<>(moduleLayers));
    }

    /**
     * Creates the facts without hints from the Maven modules.
     *
     * @param basePackage  base package
     * @param types        types
     * @param dependencies dependencies
     * @param codeRoles    types with a role from the code
     */
    public TypeFacts(final String basePackage, final SortedMap<TypeRef, TypeInfo> types,
            final SortedMap<TypeRef, SortedSet<TypeRef>> dependencies, final SortedSet<TypeRef> codeRoles) {
        this(basePackage, types, dependencies, codeRoles, null);
    }

    /**
     * Returns these facts with the layers the Maven modules of the types suggest.
     *
     * @param layers the layer by type
     * @return the facts
     */
    public TypeFacts withModuleLayers(final Map<TypeRef, ModuleLayer> layers) {
        return new TypeFacts(basePackage, types, dependencies, codeRoles, new TreeMap<>(layers));
    }

    /**
     * Returns the layer the Maven module of a type suggests.
     *
     * @param type the type
     * @return the layer; empty without hint
     */
    public Optional<ModuleLayer> moduleLayer(final TypeRef type) {
        return Optional.ofNullable(moduleLayers.get(type));
    }

    /**
     * Collects the facts and derives the dependencies from fields, method signatures, supertypes and their type
     * arguments.
     *
     * @param basePackage base package of the application
     * @param types       types of the analysed entries
     * @param codeRoles   types whose role comes from the code
     * @return the facts
     */
    public static TypeFacts of(final String basePackage, final SortedMap<TypeRef, TypeInfo> types,
            final Collection<TypeRef> codeRoles) {
        final SortedMap<TypeRef, SortedSet<TypeRef>> dependencies = new TreeMap<>();
        for (final TypeInfo info : types.values()) {
            final SortedSet<TypeRef> used = new TreeSet<>(info.supertypes());
            info.supertypeArguments().values().forEach(used::addAll);
            info.fields().stream().map(FieldInfo::type).forEach(used::add);
            for (final MethodInfo method : info.methods()) {
                used.addAll(method.parameterTypes());
                used.add(method.returnType());
            }
            used.retainAll(types.keySet());
            used.remove(info.type());
            dependencies.put(info.type(), used);
        }
        return new TypeFacts(basePackage, types, dependencies, codeRoles == null ? null : new TreeSet<>(codeRoles));
    }

    /**
     * Determines the base package: the longest package under which at least 90 % of the types lie.
     *
     * @param types the types
     * @return the base package, empty if there is none
     */
    public static Optional<String> basePackageOf(final Collection<TypeRef> types) {
        final SortedSet<String> prefixes = new TreeSet<>();
        for (final TypeRef type : types) {
            final String name = type.packageName();
            for (int dot = name.indexOf('.'); dot > 0; dot = name.indexOf('.', dot + 1)) {
                prefixes.add(name.substring(0, dot));
            }
            if (!name.isEmpty()) {
                prefixes.add(name);
            }
        }
        String best = null;
        for (final String prefix : prefixes) {
            final long below = types.stream().filter(type -> isBelow(type.packageName(), prefix)).count();
            if (below >= BASE_PACKAGE_SHARE * types.size()
                && (best == null || segments(prefix) > segments(best))) {
                best = prefix;
            }
        }
        return Optional.ofNullable(best);
    }

    /**
     * Package of a type relative to the base package.
     *
     * @param type the type
     * @return the relative package, empty for the base package itself, or the qualified package outside of it
     */
    public String relativePackage(final TypeRef type) {
        final String name = type.packageName();
        if (name.equals(basePackage)) {
            return "";
        }
        return name.startsWith(basePackage + ".") ? name.substring(basePackage.length() + 1) : name;
    }

    /**
     * Tells whether a type lies below the base package.
     *
     * @param type the type
     * @return {@code true} if its package is the base package or below
     */
    public boolean inBase(final TypeRef type) {
        return isBelow(type.packageName(), basePackage);
    }

    /**
     * The analysed type.
     *
     * @param type the type
     * @return its facts, {@code null} if it was not analysed
     */
    public TypeInfo info(final TypeRef type) {
        return types.get(type);
    }

    /**
     * Types an analysed type uses.
     *
     * @param type the type
     * @return the analysed types it uses, empty if none
     */
    public SortedSet<TypeRef> uses(final TypeRef type) {
        return dependencies.getOrDefault(type, Collections.emptySortedSet());
    }

    /**
     * Types that use an analysed type.
     *
     * @param type the type
     * @return the analysed types that use it
     */
    public SortedSet<TypeRef> usedBy(final TypeRef type) {
        final SortedSet<TypeRef> users = new TreeSet<>();
        dependencies.forEach((user, used) -> {
            if (used.contains(type)) {
                users.add(user);
            }
        });
        return users;
    }

    /**
     * All supertypes of a type, also those of its analysed supertypes.
     *
     * @param type the type
     * @return the supertypes, analysed or not
     */
    public SortedSet<TypeRef> allSupertypes(final TypeRef type) {
        final SortedSet<TypeRef> result = new TreeSet<>();
        final java.util.ArrayDeque<TypeRef> queue = new java.util.ArrayDeque<>();
        final TypeInfo info = types.get(type);
        if (info != null) {
            queue.addAll(info.supertypes());
        }
        while (!queue.isEmpty()) {
            final TypeRef next = queue.poll();
            if (result.add(next) && types.containsKey(next)) {
                queue.addAll(types.get(next).supertypes());
            }
        }
        return result;
    }

    private static boolean isBelow(final String packageName, final String prefix) {
        return packageName.equals(prefix) || packageName.startsWith(prefix + ".");
    }

    private static int segments(final String packageName) {
        return packageName.split("\\.").length;
    }
}
