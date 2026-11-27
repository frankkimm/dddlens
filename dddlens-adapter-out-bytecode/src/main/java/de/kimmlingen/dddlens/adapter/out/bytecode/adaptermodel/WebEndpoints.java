package de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel;

import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.adapter.Operation.Parameter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.bytebuddy.description.annotation.AnnotationDescription;
import net.bytebuddy.description.annotation.AnnotationSource;
import net.bytebuddy.description.enumeration.EnumerationDescription;
import net.bytebuddy.description.method.MethodDescription;
import net.bytebuddy.description.type.TypeDescription;

/**
 * Reads the HTTP endpoints a controller or resource declares itself, with Spring MVC or Jakarta REST annotations on
 * the class, its methods and the methods it inherits: method and path per endpoint, and whether it serves programs
 * (REST) or delivers pages of a web user interface.
 *
 * <p>A path on class level and one on method level are joined; several paths or several HTTP methods give one
 * endpoint per combination. A Spring mapping without HTTP method answers every method ({@link HttpEndpoint#ANY}).
 * Placeholders such as {@code ${api.prefix}} stay as they are; constants are already resolved in the class file.
 */
final class WebEndpoints {

    private final CodeTypes code;

    /**
     * Creates the reader.
     *
     * @param code own types and class path
     */
    WebEndpoints(final CodeTypes code) {
        this.code = code;
    }

    /**
     * Checks whether a class is a controller or resource: annotated with {@code @RestController},
     * {@code @Controller} or the Jakarta REST {@code @Path}.
     *
     * @param type the class
     * @return {@code true} for a concrete controller or resource
     */
    static boolean controller(final TypeDescription type) {
        if (type.isInterface() || type.isAbstract() || type.isAnnotation()) {
            return false;
        }
        return AdapterTypes.annotation(type, FrameworkCatalog.REST_CONTROLLER).isPresent()
            || AdapterTypes.annotation(type, FrameworkCatalog.CONTROLLER).isPresent()
            || HttpEndpoints.path(type).isPresent();
    }

    /**
     * Reads the endpoints of a controller or resource.
     *
     * @param type the class
     * @return endpoints in order of the methods; empty if the class declares none
     */
    List<Operation> endpoints(final TypeDescription type) {
        final boolean restController = AdapterTypes.annotation(type, FrameworkCatalog.REST_CONTROLLER).isPresent()
            || AdapterTypes.annotation(type, FrameworkCatalog.RESPONSE_BODY).isPresent();
        final boolean springController = restController
            || AdapterTypes.annotation(type, FrameworkCatalog.CONTROLLER).isPresent();
        final List<TypeDescription> supertypes = code.allSupertypes(type).stream().map(code::describe)
            .flatMap(Optional::stream).toList();
        final List<String> classPaths = springController ? springTypePaths(type, supertypes) : List.of();
        final String jaxRsPath = jaxRsTypePath(type, supertypes);
        final List<Operation> result = new ArrayList<>();
        final Set<String> seen = new LinkedHashSet<>();
        for (final MethodDescription method : methods(type, supertypes)) {
            final List<MethodDescription> declarations = declarations(method, supertypes);
            if (springController) {
                spring(declarations).ifPresent(mapping -> {
                    final boolean page = !restController && page(method, declarations);
                    for (final String classPath : classPaths) {
                        for (final String methodPath : mapping.paths()) {
                            for (final String verb : mapping.methods()) {
                                add(result, seen, method, new HttpEndpoint(verb, classPath, methodPath, page));
                            }
                        }
                    }
                });
            }
            if (jaxRsPath != null) {
                for (final MethodDescription declaration : declarations) {
                    final Optional<HttpEndpoint> endpoint = HttpEndpoints.endpoint(declaration, jaxRsPath);
                    if (endpoint.isPresent()) {
                        add(result, seen, method, endpoint.get());
                        break;
                    }
                }
            }
        }
        return result;
    }

    /**
     * Reads the operations of a declared client interface with Spring mapping annotations, e.g. of a Feign client.
     *
     * @param client   the interface
     * @param typePath path that applies to all methods, e.g. the {@code path} of the Feign client; {@code null} to
     *                 take the {@code @RequestMapping} of the interface
     * @return the operations, with endpoint where one is declared
     */
    List<Operation> clientOperations(final TypeDescription client, final String typePath) {
        final List<TypeDescription> supertypes = code.allSupertypes(client).stream().map(code::describe)
            .flatMap(Optional::stream).toList();
        final List<String> classPaths = typePath != null ? List.of(typePath) : springTypePaths(client, supertypes);
        final String jaxRsPath = jaxRsTypePath(client, supertypes);
        final List<Operation> result = new ArrayList<>();
        final Set<String> seen = new LinkedHashSet<>();
        final List<TypeDescription> all = new ArrayList<>();
        all.add(client);
        all.addAll(supertypes);
        for (final TypeDescription api : all) {
            for (final MethodDescription method : declaredMethods(api)) {
                if (method.isStatic() || method.isSynthetic() || method.isBridge() || !method.isMethod()) {
                    continue;
                }
                final Optional<Mapping> mapping = spring(List.of(method));
                if (mapping.isPresent()) {
                    for (final String classPath : classPaths) {
                        for (final String methodPath : mapping.get().paths()) {
                            for (final String verb : mapping.get().methods()) {
                                add(result, seen, method, new HttpEndpoint(verb, classPath, methodPath, false));
                            }
                        }
                    }
                } else if (jaxRsPath != null) {
                    HttpEndpoints.endpoint(method, typePath != null ? typePath : jaxRsPath)
                        .ifPresent(endpoint -> add(result, seen, method, endpoint));
                }
            }
        }
        return result;
    }

    private static void add(final List<Operation> result, final Set<String> seen, final MethodDescription method,
            final HttpEndpoint endpoint) {
        if (seen.add(endpoint.method() + " " + endpoint.path())) {
            result.add(new Operation(method.getName(), AdapterTypes.render(method.getReturnType()),
                method.getParameters().stream().map(parameter -> new Parameter(parameter.isNamed()
                    ? parameter.getName() : null, AdapterTypes.render(parameter.getType()),
                    AdapterTypes.basic(parameter.getType()))).toList(), endpoint));
        }
    }

    /**
     * Instance methods of the class and of its superclasses that are not private, each signature once, nearest
     * first.
     */
    private List<MethodDescription> methods(final TypeDescription type, final List<TypeDescription> supertypes) {
        final Map<String, MethodDescription> result = new LinkedHashMap<>();
        final List<TypeDescription> classes = new ArrayList<>();
        classes.add(type);
        supertypes.stream().filter(supertype -> !supertype.isInterface()).forEach(classes::add);
        for (final TypeDescription current : classes) {
            for (final MethodDescription method : declaredMethods(current)) {
                // Spring also maps methods that are not public; the mapping annotation decides.
                if (method.isMethod() && !method.isPrivate() && !method.isStatic() && !method.isSynthetic()
                    && !method.isBridge() && !"java.lang.Object".equals(current.getName())) {
                    result.putIfAbsent(signature(method), method);
                }
            }
        }
        return new ArrayList<>(result.values());
    }

    /**
     * The method and the methods it overrides or implements: their annotations apply to it.
     */
    private static List<MethodDescription> declarations(final MethodDescription method,
            final List<TypeDescription> supertypes) {
        final List<MethodDescription> result = new ArrayList<>();
        result.add(method);
        final String signature = signature(method);
        for (final TypeDescription supertype : supertypes) {
            declaredMethods(supertype).stream().filter(candidate -> signature(candidate).equals(signature))
                .findFirst().ifPresent(result::add);
        }
        return result;
    }

    private static List<MethodDescription> declaredMethods(final TypeDescription type) {
        try {
            return type.getDeclaredMethods().stream().map(MethodDescription.class::cast).toList();
        } catch (final IllegalStateException e) {
            return List.of();
        }
    }

    private static String signature(final MethodDescription method) {
        try {
            return method.getName() + method.asDefined().getDescriptor().replaceAll("\\).*", ")");
        } catch (final IllegalStateException e) {
            return method.getName() + "/" + method.getParameters().size();
        }
    }

    /**
     * Whether a method of a {@code @Controller} without {@code @ResponseBody} delivers a page: it returns a view
     * name, a view or nothing.
     */
    private static boolean page(final MethodDescription method, final List<MethodDescription> declarations) {
        if (declarations.stream().anyMatch(declaration -> AdapterTypes.annotation(declaration,
            FrameworkCatalog.RESPONSE_BODY).isPresent())) {
            return false;
        }
        try {
            final String result = method.getReturnType().asErasure().getName();
            return FrameworkCatalog.VIEW_RESULTS.contains(result);
        } catch (final IllegalStateException e) {
            return false;
        }
    }

    // ------------------------------------------------------------------------------------------- Spring MVC

    /**
     * Paths of the class: those of its {@code @RequestMapping} or of the first supertype with one; one empty path
     * without.
     */
    private static List<String> springTypePaths(final TypeDescription type, final List<TypeDescription> supertypes) {
        final List<TypeDescription> candidates = new ArrayList<>();
        candidates.add(type);
        candidates.addAll(supertypes);
        for (final TypeDescription candidate : candidates) {
            final Optional<AnnotationDescription> mapping = AdapterTypes.annotation(candidate,
                FrameworkCatalog.REQUEST_MAPPING);
            if (mapping.isPresent()) {
                final List<String> paths = paths(mapping.get());
                return paths.isEmpty() ? List.of("") : paths;
            }
        }
        return List.of("");
    }

    /**
     * Mapping of a method: from the first declaration with a Spring mapping annotation.
     */
    private static Optional<Mapping> spring(final List<MethodDescription> declarations) {
        for (final MethodDescription declaration : declarations) {
            for (final AnnotationDescription annotation : annotations(declaration)) {
                final String name = annotation.getAnnotationType().getName();
                final String verb = FrameworkCatalog.METHOD_MAPPINGS.get(name);
                if (verb != null) {
                    return Optional.of(new Mapping(orEmpty(paths(annotation)), List.of(verb)));
                }
                if (FrameworkCatalog.REQUEST_MAPPING.equals(name)) {
                    final List<String> verbs = enumerations(annotation, "method");
                    return Optional.of(new Mapping(orEmpty(paths(annotation)),
                        verbs.isEmpty() ? List.of(HttpEndpoint.ANY) : verbs));
                }
            }
        }
        return Optional.empty();
    }

    private static List<String> orEmpty(final List<String> paths) {
        return paths.isEmpty() ? List.of("") : paths;
    }

    private static List<String> paths(final AnnotationDescription mapping) {
        final List<String> paths = new ArrayList<>(texts(mapping, "value"));
        texts(mapping, "path").stream().filter(path -> !paths.contains(path)).forEach(paths::add);
        return paths;
    }

    private static List<AnnotationDescription> annotations(final AnnotationSource source) {
        try {
            return source.getDeclaredAnnotations().stream().toList();
        } catch (final IllegalStateException e) {
            return List.of();
        }
    }

    // ---------------------------------------------------------------------------------------------- JAX-RS

    /**
     * Path of a Jakarta REST resource: its own {@code @Path} or that of a supertype; {@code null} if neither the
     * class nor a supertype carries one.
     */
    private static String jaxRsTypePath(final TypeDescription type, final List<TypeDescription> supertypes) {
        final Optional<String> own = HttpEndpoints.path(type);
        if (own.isPresent()) {
            return own.get();
        }
        for (final TypeDescription supertype : supertypes) {
            final Optional<String> inherited = HttpEndpoints.path(supertype);
            if (inherited.isPresent()) {
                return inherited.get();
            }
        }
        return null;
    }

    // ---------------------------------------------------------------------------------------------- values

    /**
     * Reads a text value of an annotation that may be a single text or an array of texts.
     *
     * @param annotation the annotation
     * @param property   name of the value
     * @return the texts, without blank ones; empty if the value is missing
     */
    static List<String> texts(final AnnotationDescription annotation, final String property) {
        try {
            final Object value = annotation.getValue(property).resolve();
            if (value instanceof String text) {
                return text.isBlank() ? List.of() : List.of(text.strip());
            }
            if (value instanceof String[] array) {
                return java.util.Arrays.stream(array).filter(text -> !text.isBlank()).map(String::strip).toList();
            }
        } catch (final IllegalArgumentException | IllegalStateException e) {
            // Value not set.
        }
        return List.of();
    }

    private static List<String> enumerations(final AnnotationDescription annotation, final String property) {
        try {
            final Object value = annotation.getValue(property).resolve();
            if (value instanceof EnumerationDescription[] array) {
                return java.util.Arrays.stream(array).map(EnumerationDescription::getValue).toList();
            }
            if (value instanceof EnumerationDescription single) {
                return List.of(single.getValue());
            }
        } catch (final IllegalArgumentException | IllegalStateException e) {
            // Value not set.
        }
        return List.of();
    }

    /**
     * Paths and HTTP methods of a Spring mapping.
     */
    private record Mapping(List<String> paths, List<String> methods) {
    }
}
