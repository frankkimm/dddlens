package de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel;

import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import net.bytebuddy.description.annotation.AnnotationDescription;
import net.bytebuddy.description.annotation.AnnotationSource;
import net.bytebuddy.description.method.MethodDescription;
import net.bytebuddy.description.type.TypeDescription;

/**
 * Reads HTTP methods and paths from Jakarta REST (JAX-RS) annotations, in the namespaces {@code jakarta.ws.rs} and
 * {@code javax.ws.rs}. The HTTP method comes from {@code @GET}, {@code @POST} and the other method annotations or
 * from an annotation that is itself annotated with {@code @HttpMethod}; the path from {@code @Path} on type and
 * method.
 */
final class HttpEndpoints {

    private static final List<String> NAMESPACES = List.of("jakarta.ws.rs.", "javax.ws.rs.");

    private static final List<String> METHODS = List.of("GET", "POST", "PUT", "DELETE", "PATCH", "HEAD", "OPTIONS");

    private HttpEndpoints() {
    }

    /**
     * Path the element declares itself.
     *
     * @param source type or method
     * @return the path, if the element carries {@code @Path}
     */
    static Optional<String> path(final AnnotationSource source) {
        for (final String namespace : NAMESPACES) {
            final Optional<AnnotationDescription> path = AdapterTypes.annotation(source, namespace + "Path");
            if (path.isPresent()) {
                return Optional.of(AdapterTypes.text(path.get(), "value").orElse(""));
            }
        }
        return Optional.empty();
    }

    /**
     * Path of a type: its own {@code @Path} or else that of the first supertype with one.
     *
     * @param type       the type
     * @param supertypes names of all supertypes of the type, nearest first
     * @param find       finds the description of a type by name
     * @return the path; empty if neither the type nor a supertype declares one
     */
    static String typePath(final TypeDescription type, final List<String> supertypes,
            final Function<String, Optional<TypeDescription>> find) {
        final Optional<String> own = path(type);
        if (own.isPresent()) {
            return own.get();
        }
        for (final String name : supertypes) {
            final Optional<String> inherited = find.apply(name).flatMap(HttpEndpoints::path);
            if (inherited.isPresent()) {
                return inherited.get();
            }
        }
        return "";
    }

    /**
     * Endpoint of a method.
     *
     * @param method   the method
     * @param typePath path of the type that applies to the method
     * @return the endpoint; empty if the method declares no HTTP method
     */
    static Optional<HttpEndpoint> endpoint(final MethodDescription method, final String typePath) {
        return httpMethod(method)
            .map(verb -> new HttpEndpoint(verb, typePath, path(method).orElse("")));
    }

    private static Optional<String> httpMethod(final MethodDescription method) {
        final List<AnnotationDescription> annotations;
        try {
            annotations = method.getDeclaredAnnotations().stream().toList();
        } catch (final IllegalStateException e) {
            return Optional.empty();
        }
        for (final AnnotationDescription annotation : annotations) {
            final String name = annotation.getAnnotationType().getName();
            for (final String namespace : NAMESPACES) {
                if (name.startsWith(namespace) && METHODS.contains(name.substring(namespace.length()))) {
                    return Optional.of(name.substring(namespace.length()));
                }
            }
            final Optional<String> meta = metaMethod(annotation);
            if (meta.isPresent()) {
                return meta;
            }
        }
        return Optional.empty();
    }

    /**
     * HTTP method of an own method annotation such as {@code @MERGE}, which carries {@code @HttpMethod("MERGE")}.
     */
    private static Optional<String> metaMethod(final AnnotationDescription annotation) {
        for (final String namespace : NAMESPACES) {
            final Optional<AnnotationDescription> httpMethod = AdapterTypes.annotation(annotation.getAnnotationType(),
                namespace + "HttpMethod");
            if (httpMethod.isPresent()) {
                return AdapterTypes.text(httpMethod.get(), "value");
            }
        }
        return Optional.empty();
    }
}
