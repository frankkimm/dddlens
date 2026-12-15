package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import de.kimmlingen.dddlens.adapter.out.java.ClassFiles;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.model.PackagePattern;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.bytebuddy.description.field.FieldDescription;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.dynamic.ClassFileLocator;
import net.bytebuddy.pool.TypePool;

/**
 * Own types of the application (below the base package) from the analysed entries and the class path, read with a
 * Byte Buddy type pool without loading any class.
 */
final class CodeTypes implements AutoCloseable {

    private final ClassFileLocator locator;

    private final TypePool pool;

    private final Map<String, TypeDescription> types = new LinkedHashMap<>();

    private final String prefix;

    private final List<PackagePattern> outside;

    /** Per type read from the sources the types it refers to that were found neither in the project nor elsewhere. */
    private final Map<String, Set<String>> missing = new LinkedHashMap<>();

    /**
     * Reads the own types.
     *
     * @param input       class input
     * @param basePackage base package of the own types
     */
    CodeTypes(final AnalysisInput input, final String basePackage) {
        this(input, basePackage, List.of());
    }

    /**
     * Reads the own types: those below the base package and those in the packages of the scope that lie outside it
     * (patterns with a leading {@code ..}).
     *
     * @param input       class input
     * @param basePackage base package of the own types
     * @param outside     patterns of own packages outside the base package
     */
    CodeTypes(final AnalysisInput input, final String basePackage, final List<PackagePattern> outside) {
        this.locator = ClassFiles.locator(input);
        this.pool = TypePool.Default.WithLazyResolution.of(locator);
        this.prefix = basePackage.isEmpty() ? "" : basePackage + ".";
        this.outside = List.copyOf(outside);
        if (input.basis() != null && input.basis().sources() != null) {
            input.basis().sources().missingTypes().forEach((type, users) -> users.forEach(user -> missing
                .computeIfAbsent(user, key -> new LinkedHashSet<>()).add(type)));
        }
        final List<java.nio.file.Path> entries = new ArrayList<>(input.analysisEntries());
        entries.addAll(input.classpath());
        for (final String name : ClassFiles.list(entries).keySet()) {
            if (!own(name) || name.endsWith("package-info") || name.endsWith("module-info")) {
                continue;
            }
            final TypePool.Resolution resolution = pool.describe(name);
            if (resolution.isResolved()) {
                final TypeDescription type = resolution.resolve();
                if (!type.isAnonymousType() && !type.isLocalType() && !type.isSynthetic()) {
                    types.put(name, type);
                }
            }
        }
    }

    /**
     * The patterns of the scope that name own packages outside the base package, those with a leading {@code ..}.
     *
     * @param configuration the configuration
     * @return the patterns
     */
    static List<PackagePattern> outside(final DddlensConfiguration configuration) {
        return configuration.scope() == null ? List.of() : configuration.scope().packages().stream()
            .filter(pattern -> pattern.startsWith("..")).map(PackagePattern::new).toList();
    }

    /**
     * Returns the types a type read from the sources refers to that were found nowhere.
     *
     * @param type binary name of the type
     * @return the names as the compiler reports them; empty if there are none
     */
    Set<String> missingTypes(final String type) {
        return missing.getOrDefault(type, Set.of());
    }

    /**
     * Checks whether a type is an own one: below the base package or in a package of the scope outside it.
     *
     * @param name binary name of the type
     * @return {@code true} if it is own
     */
    boolean own(final String name) {
        if (name.startsWith(prefix)) {
            return true;
        }
        final int dot = name.lastIndexOf('.');
        final String packageName = dot < 0 ? "" : name.substring(0, dot);
        return outside.stream().anyMatch(pattern -> pattern.matches(packageName));
    }

    /**
     * Returns the own types.
     *
     * @return types by binary name, sorted by name
     */
    Map<String, TypeDescription> types() {
        return types;
    }

    /**
     * Finds an own type.
     *
     * @param name binary name
     * @return the type, if it is an own type
     */
    Optional<TypeDescription> find(final String name) {
        return Optional.ofNullable(types.get(name));
    }

    /**
     * Describes any type, also outside the own types.
     *
     * @param name binary name
     * @return the type, if it can be resolved
     */
    Optional<TypeDescription> describe(final String name) {
        final TypeDescription known = types.get(name);
        if (known != null) {
            return Optional.of(known);
        }
        final TypePool.Resolution resolution = pool.describe(name);
        return resolution.isResolved() ? Optional.of(resolution.resolve()) : Optional.empty();
    }

    /**
     * Returns the bytes of the class file of a type.
     *
     * @param name binary name
     * @return the class file, if it can be located
     */
    Optional<byte[]> classFile(final String name) {
        try {
            final ClassFileLocator.Resolution resolution = locator.locate(name);
            return resolution.isResolved() ? Optional.of(resolution.resolve()) : Optional.empty();
        } catch (final IOException e) {
            return Optional.empty();
        }
    }

    /**
     * Returns all supertypes, direct and indirect.
     *
     * @param type the type
     * @return binary names of all supertypes that can be resolved
     */
    Set<String> allSupertypes(final TypeDescription type) {
        final Set<String> result = new LinkedHashSet<>();
        collectSupertypes(type, result);
        return result;
    }

    /**
     * Returns the non-static fields of a type including those of its own superclasses.
     *
     * @param type the type
     * @return fields in declaration order, own fields first
     */
    List<FieldDescription> instanceFields(final TypeDescription type) {
        final List<FieldDescription> fields = new ArrayList<>();
        TypeDescription current = type;
        while (current != null) {
            current.getDeclaredFields().stream().filter(field -> !field.isStatic()).forEach(fields::add);
            current = ownSuperClass(current);
        }
        return fields;
    }

    /**
     * Closes the class file locator.
     */
    @Override
    public void close() {
        try {
            locator.close();
        } catch (final IOException e) {
            // Nothing left to release.
        }
    }

    private TypeDescription ownSuperClass(final TypeDescription type) {
        try {
            final TypeDescription.Generic superClass = type.getSuperClass();
            return superClass == null ? null : types.get(superClass.asErasure().getName());
        } catch (final IllegalStateException e) {
            return null;
        }
    }

    /**
     * Returns the direct supertypes of a type that cannot be found, from its class file.
     *
     * @param type the type
     * @return binary names of the missing superclass and interfaces; empty if there are none
     */
    List<String> missingDirectSupertypes(final TypeDescription type) {
        return directSupertypes(type).stream().filter(name -> describe(name).isEmpty()).toList();
    }

    private List<String> directSupertypes(final TypeDescription type) {
        final List<String> names = new ArrayList<>();
        try {
            final TypeDescription.Generic superClass = type.getSuperClass();
            if (superClass != null && !Object.class.getName().equals(superClass.asErasure().getName())) {
                names.add(superClass.asErasure().getName());
            }
            for (final TypeDescription.Generic anInterface : type.getInterfaces()) {
                names.add(anInterface.asErasure().getName());
            }
        } catch (final IllegalStateException e) {
            // The supertype is not on the class path; the search ends here.
        }
        return names;
    }

    private void collectSupertypes(final TypeDescription type, final Set<String> result) {
        for (final String name : directSupertypes(type)) {
            if (result.add(name)) {
                describe(name).ifPresent(supertype -> collectSupertypes(supertype, result));
            }
        }
    }
}
