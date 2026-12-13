package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.PackagePattern;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.bytebuddy.description.annotation.AnnotationDescription;
import net.bytebuddy.description.annotation.AnnotationSource;
import net.bytebuddy.description.method.MethodDescription;
import net.bytebuddy.description.method.ParameterDescription;
import net.bytebuddy.description.type.TypeDefinition;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.pool.TypePool;

/**
 * Shared type helpers for reading adapters: recognising own types, resolving generic types, reading annotations and
 * writing declared types in short form.
 */
final class AdapterTypes {

    private final CodeTypes code;

    private final String basePackage;

    private final PackagePattern apiModels;

    private final ArchitectureModel model;

    /**
     * Creates the helpers.
     *
     * @param code        own types
     * @param basePackage base package of the own types
     * @param apiModels   package pattern of the generated API models, or {@code null}
     * @param model       the model with the roles of domain and application types
     */
    AdapterTypes(final CodeTypes code, final String basePackage, final PackagePattern apiModels,
            final ArchitectureModel model) {
        this.code = code;
        this.basePackage = basePackage;
        this.apiModels = apiModels;
        this.model = model;
    }

    /**
     * Returns the own types.
     *
     * @return the types
     */
    CodeTypes code() {
        return code;
    }

    /**
     * Checks whether a type is an own type.
     *
     * @param type the type
     * @return {@code true} if it lies below the base package or in a package of the scope outside it
     */
    boolean own(final TypeDescription type) {
        return basePackage.isEmpty() || code.own(type.getName());
    }

    /**
     * Checks whether a type is a generated API model.
     *
     * @param type the type
     * @return {@code true} if it lies in the package of the API models
     */
    boolean apiModel(final TypeDescription type) {
        return apiModels != null && own(type) && apiModels.matches(packageName(type));
    }

    /**
     * Returns the roles of a type.
     *
     * @param type the type
     * @return the roles; empty without roles
     */
    ResolvedRoles roles(final TypeDescription type) {
        return model.rolesOf(TypeRef.of(type.getName()));
    }

    /**
     * The type of a parameter; {@code null} if it cannot be resolved, e.g. a model generated during the build that the
     * analysis of the sources does not have.
     *
     * @param parameter the parameter
     * @return its type or {@code null}
     */
    static TypeDescription.Generic type(final ParameterDescription parameter) {
        try {
            return parameter.getType();
        } catch (final IllegalStateException e) {
            return null;
        }
    }

    /**
     * The return type of a method; {@code null} if it cannot be resolved.
     *
     * @param method the method
     * @return its return type or {@code null}
     */
    static TypeDescription.Generic returnType(final MethodDescription method) {
        try {
            return method.getReturnType();
        } catch (final IllegalStateException e) {
            return null;
        }
    }

    /**
     * A type as written in a signature, also when it cannot be resolved: then the simple name of the missing type.
     *
     * @param type access to the type, e.g. {@code parameter::getType}
     * @return the rendered type; {@code ?} if not even its name is known
     */
    static String rendered(final Supplier<? extends TypeDefinition> type) {
        try {
            return render(type.get());
        } catch (final TypePool.Resolution.NoSuchTypeException e) {
            return e.getName().replaceAll("[\\w$]+\\.", "");
        } catch (final IllegalStateException e) {
            return "?";
        }
    }

    /**
     * Determines the own types of a generic type: the type itself, type arguments and array components.
     *
     * <p>{@code List<Optional<Customer>>} yields {@code Customer}.
     *
     * @param type generic type of a field, parameter or return value
     * @return own types in order of appearance
     */
    List<TypeDescription> ownTypes(final TypeDefinition type) {
        final Set<TypeDescription> result = new LinkedHashSet<>();
        collect(type, result, 0);
        return new ArrayList<>(result);
    }

    private void collect(final TypeDefinition type, final Set<TypeDescription> result, final int depth) {
        if (type == null || depth > 5) {
            return;
        }
        try {
            if (type.isArray()) {
                collect(type.getComponentType(), result, depth + 1);
                return;
            }
            final TypeDescription.Generic generic = type.asGenericType();
            switch (generic.getSort()) {
                case PARAMETERIZED -> {
                    addOwn(generic.asErasure(), result);
                    generic.getTypeArguments().forEach(argument -> collect(argument, result, depth + 1));
                }
                case WILDCARD -> {
                    generic.getUpperBounds().forEach(bound -> collect(bound, result, depth + 1));
                    generic.getLowerBounds().forEach(bound -> collect(bound, result, depth + 1));
                }
                case NON_GENERIC -> addOwn(generic.asErasure(), result);
                default -> {
                    // Type variables carry no own type.
                }
            }
        } catch (final IllegalStateException e) {
            // The type is not on the class path; then it is no own type.
        }
    }

    private void addOwn(final TypeDescription type, final Set<TypeDescription> result) {
        if (!type.isPrimitive() && own(type)) {
            // every own class file is among the code; a type missing there, e.g. a model generated during the build
            // when the sources are compiled without it, is left out
            code.find(type.getName()).ifPresent(result::add);
        }
    }

    /**
     * Presents a generic type with simple class names, e.g. {@code List<Customer>}.
     *
     * @param type the type
     * @return presentation without characters that nomnoml reads as syntax
     */
    static String render(final TypeDefinition type) {
        try {
            if (type.isArray()) {
                return render(type.getComponentType()) + "...";
            }
            final TypeDescription.Generic generic = type.asGenericType();
            return switch (generic.getSort()) {
                case PARAMETERIZED -> generic.asErasure().getSimpleName() + generic.getTypeArguments().stream()
                    .map(AdapterTypes::render).collect(Collectors.joining(", ", "<", ">"));
                case WILDCARD -> "?";
                case VARIABLE, VARIABLE_SYMBOLIC -> generic.getSymbol();
                default -> generic.asErasure().getSimpleName();
            };
        } catch (final IllegalStateException e) {
            return type.getTypeName().replaceAll("[\\w$]+\\.", "");
        }
    }

    /**
     * Finds an annotation by the name of its type, without loading it.
     *
     * @param source         annotated element
     * @param annotationName binary name of the annotation
     * @return the annotation, if present
     */
    static Optional<AnnotationDescription> annotation(final AnnotationSource source, final String annotationName) {
        try {
            return source.getDeclaredAnnotations().stream()
                .filter(annotation -> annotation.getAnnotationType().getName().equals(annotationName))
                .findFirst();
        } catch (final IllegalStateException e) {
            return Optional.empty();
        }
    }

    /**
     * Reads a text value of an annotation.
     *
     * @param annotation the annotation
     * @param property   name of the value
     * @return the value, if set and not blank
     */
    static Optional<String> text(final AnnotationDescription annotation, final String property) {
        try {
            final Object value = annotation.getValue(property).resolve();
            return value instanceof String text && !text.isBlank() ? Optional.of(text) : Optional.empty();
        } catch (final IllegalArgumentException | IllegalStateException e) {
            return Optional.empty();
        }
    }

    /**
     * Reads a value of an annotation that is itself an annotation or an array of annotations and returns the first
     * one.
     *
     * @param annotation the annotation
     * @param property   name of the value
     * @return the first contained annotation, if present
     */
    static Optional<AnnotationDescription> nested(final AnnotationDescription annotation, final String property) {
        try {
            final Object value = annotation.getValue(property).resolve();
            if (value instanceof AnnotationDescription single) {
                return Optional.of(single);
            }
            if (value instanceof AnnotationDescription[] array && array.length > 0) {
                return Optional.of(array[0]);
            }
        } catch (final IllegalArgumentException | IllegalStateException e) {
            // Value not set.
        }
        return Optional.empty();
    }

    /**
     * Reads a value of an annotation that is a list of classes.
     *
     * @param annotation the annotation
     * @param property   name of the value
     * @return the classes; empty if the value is missing
     */
    static List<TypeDescription> types(final AnnotationDescription annotation, final String property) {
        try {
            final Object value = annotation.getValue(property).resolve();
            if (value instanceof TypeDescription[] array) {
                return List.of(array);
            }
            if (value instanceof TypeDescription single) {
                return List.of(single);
            }
        } catch (final IllegalArgumentException | IllegalStateException e) {
            // Value not set.
        }
        return List.of();
    }

    /**
     * Checks whether a type is a simple value whose meaning only a name tells: a primitive or a type of
     * {@code java.lang}, {@code java.time} or {@code java.math}, or a {@code UUID}.
     *
     * @param type the type
     * @return {@code true} for a simple value
     */
    static boolean basic(final TypeDefinition type) {
        try {
            final TypeDescription erasure = type.asErasure();
            if (erasure.isPrimitive()) {
                return true;
            }
            final String name = erasure.getName();
            return name.startsWith("java.lang.") || name.startsWith("java.time.") || name.startsWith("java.math.")
                || "java.util.UUID".equals(name);
        } catch (final IllegalStateException e) {
            return false;
        }
    }

    /**
     * Returns the package of a type.
     *
     * @param type the type
     * @return package name; empty in the default package
     */
    static String packageName(final TypeDescription type) {
        final int dot = type.getName().lastIndexOf('.');
        return dot < 0 ? "" : type.getName().substring(0, dot);
    }
}
