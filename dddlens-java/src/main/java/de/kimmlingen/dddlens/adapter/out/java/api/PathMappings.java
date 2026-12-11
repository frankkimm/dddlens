package de.kimmlingen.dddlens.adapter.out.java.api;

import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.adapter.Operation.Parameter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * Building block for technologies that map HTTP endpoints with annotations on types and methods: the methods a
 * controller handles requests with, the declarations in supertypes whose annotations apply to them, the path of a
 * type and the operations of the endpoints.
 */
public final class PathMappings {

    private PathMappings() {
    }

    /**
     * Returns the supertypes of a type that the code can describe, nearest first.
     *
     * @param type the type
     * @param code the code of the application
     * @return the supertypes
     */
    public static List<JavaType> supertypes(final JavaType type, final JavaCode code) {
        return code.allSupertypes(type).stream().map(code::describe).flatMap(Optional::stream).toList();
    }

    /**
     * Returns the instance methods of a class and of its superclasses that are not private, each signature once,
     * nearest first; methods of {@code Object} are left out.
     *
     * @param type       the class
     * @param supertypes its supertypes, nearest first
     * @return the methods
     */
    public static List<JavaMethod> handlerMethods(final JavaType type, final List<JavaType> supertypes) {
        final Map<String, JavaMethod> result = new LinkedHashMap<>();
        final List<JavaType> classes = new ArrayList<>();
        classes.add(type);
        supertypes.stream().filter(supertype -> !supertype.isInterface()).forEach(classes::add);
        for (final JavaType current : classes) {
            if ("java.lang.Object".equals(current.name())) {
                continue;
            }
            for (final JavaMethod method : current.methods()) {
                if (!method.isPrivate() && !method.isStatic()) {
                    result.putIfAbsent(method.signature(), method);
                }
            }
        }
        return new ArrayList<>(result.values());
    }

    /**
     * Returns the method and the methods of the supertypes it overrides or implements, whose annotations apply to
     * it.
     *
     * @param method     the method
     * @param supertypes supertypes of its class, nearest first
     * @return the method first, then one declaration per supertype that has one
     */
    public static List<JavaMethod> declarations(final JavaMethod method, final List<JavaType> supertypes) {
        final List<JavaMethod> result = new ArrayList<>();
        result.add(method);
        final String signature = method.signature();
        for (final JavaType supertype : supertypes) {
            supertype.methods().stream().filter(candidate -> candidate.signature().equals(signature)).findFirst()
                .ifPresent(result::add);
        }
        return result;
    }

    /**
     * Returns the path of a type: its own, else that of the first supertype that declares one.
     *
     * @param type       the type
     * @param supertypes its supertypes, nearest first
     * @param path       the path a type declares itself
     * @return the path; empty if neither the type nor a supertype declares one
     */
    public static Optional<String> typePath(final JavaType type, final List<JavaType> supertypes,
            final Function<JavaType, Optional<String>> path) {
        final Optional<String> own = path.apply(type);
        if (own.isPresent()) {
            return own;
        }
        return supertypes.stream().map(path).flatMap(Optional::stream).findFirst();
    }

    /**
     * Builds the operation of a method with its endpoint.
     *
     * @param method   the method
     * @param endpoint the endpoint; {@code null} for an operation without one
     * @return the operation
     */
    public static Operation operation(final JavaMethod method, final HttpEndpoint endpoint) {
        return new Operation(method.name(), method.returnType().render(), method.parameters().stream()
            .map(parameter -> new Parameter(parameter.name(), parameter.type().render(), parameter.type().basic()))
            .toList(), endpoint);
    }

    /**
     * Adds the operation of an endpoint unless an endpoint with the same HTTP method and path is there already.
     *
     * @param result   the operations so far
     * @param seen     keys of the endpoints so far
     * @param method   the method
     * @param endpoint the endpoint
     */
    public static void add(final List<Operation> result, final Set<String> seen, final JavaMethod method,
            final HttpEndpoint endpoint) {
        if (seen.add(endpoint.method() + " " + endpoint.path())) {
            result.add(operation(method, endpoint));
        }
    }

    /**
     * Tells whether a type implements an interface that the build generates from a description of interfaces and
     * that the code therefore does not hold, e.g. {@code OwnersApi} of an OpenAPI generator read from the sources:
     * a missing type named {@code …Api} that the type refers to (the compiler leaves it out of the class) or that it
     * names as interface.
     *
     * @param type the type
     * @param code the code of the application
     * @return {@code true} with such an interface
     */
    public static boolean implementsGenerated(final JavaType type, final JavaCode code) {
        return code.missingTypes(type.name()).stream().anyMatch(PathMappings::generatedInterface)
            || type.interfaces().stream().map(JavaTypeRef::name)
                .anyMatch(name -> generatedInterface(name) && code.describe(name).isEmpty());
    }

    /** The name of an interface an OpenAPI generator creates: it ends with {@code Api}. */
    private static boolean generatedInterface(final String name) {
        final String simple = name.substring(name.lastIndexOf('.') + 1);
        return simple.endsWith("Api") && simple.length() > "Api".length() && !name.startsWith("java.");
    }

    /**
     * Tells whether the type itself declares the method, not one of its superclasses.
     *
     * @param type   the type
     * @param method the method
     * @return {@code true} if the type declares it
     */
    public static boolean declaredBy(final JavaType type, final JavaMethod method) {
        return type.methods().stream().anyMatch(own -> own.signature().equals(method.signature()));
    }

    /**
     * Adds an endpoint whose HTTP method and path the generated interface declares: one per public method, with the
     * path of the type; the matching with the description completes it ({@link HttpEndpoint#GENERATED}).
     *
     * @param result   the operations so far
     * @param seen     keys of the endpoints so far
     * @param method   the method
     * @param typePath the path of the type
     */
    public static void addGenerated(final List<Operation> result, final Set<String> seen, final JavaMethod method,
            final String typePath) {
        if (method.isPublic() && !method.isStatic() && !method.name().startsWith("<")
            && seen.add(HttpEndpoint.GENERATED + " " + method.name())) {
            final HttpEndpoint endpoint = new HttpEndpoint(HttpEndpoint.GENERATED, typePath, "");
            try {
                result.add(operation(method, endpoint));
            } catch (final RuntimeException e) {
                // the models of the description are generated as well and missing: name and endpoint suffice
                result.add(new Operation(method.name(), "?", List.of(), endpoint));
            }
        }
    }
}
