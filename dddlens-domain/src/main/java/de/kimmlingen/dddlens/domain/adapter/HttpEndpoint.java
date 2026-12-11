package de.kimmlingen.dddlens.domain.adapter;

import java.util.Locale;
import java.util.Objects;

/**
 * HTTP method and path of an operation, as declared on the interface: the path of the type and the path of the
 * method. The type path can be replaced, because an implementing class may declare its own.
 *
 * @param method     HTTP method in upper case, e.g. {@code GET}; {@link #ANY} if the declaration names none
 * @param typePath   path declared on the type; empty if there is none
 * @param methodPath path declared on the method; empty if there is none
 * @param page       {@code true} if the endpoint delivers a page of a web user interface instead of data for programs
 */
public record HttpEndpoint(String method, String typePath, String methodPath, boolean page) {

    /** Method of an endpoint whose declaration names no HTTP method: it answers every method. */
    public static final String ANY = "ANY";

    /**
     * Method of an endpoint whose method and path an interface declares that the build generates from a description
     * of interfaces, e.g. with an OpenAPI generator, and that the sources therefore do not hold: only the path of the
     * type is known; the operation of the description whose identifier is the name of the method completes it.
     */
    public static final String GENERATED = "GENERATED";

    /**
     * Tells whether the HTTP method and the path of the endpoint come from a description of interfaces still.
     *
     * @return {@code true} for {@link #GENERATED}
     */
    public boolean generated() {
        return GENERATED.equals(method);
    }

    /**
     * Creates an endpoint for programs.
     *
     * @param method     HTTP method, not blank
     * @param typePath   path of the type or {@code null}
     * @param methodPath path of the method or {@code null}
     */
    public HttpEndpoint(final String method, final String typePath, final String methodPath) {
        this(method, typePath, methodPath, false);
    }

    /**
     * Validates the components; the method is turned into upper case, missing paths become empty.
     *
     * @param method     HTTP method, not blank
     * @param typePath   path of the type or {@code null}
     * @param methodPath path of the method or {@code null}
     * @param page       delivers a page of a web user interface
     */
    public HttpEndpoint {
        Objects.requireNonNull(method, "method");
        if (method.isBlank()) {
            throw new IllegalArgumentException("HTTP method must not be blank");
        }
        method = method.strip().toUpperCase(Locale.ROOT);
        typePath = typePath == null ? "" : typePath.strip();
        methodPath = methodPath == null ? "" : methodPath.strip();
    }

    /**
     * The full path: type path and method path joined with one slash, as declared otherwise.
     *
     * @return the path, at least {@code /}
     */
    public String path() {
        final String type = trimTrailingSlash(typePath);
        final String own = methodPath.isEmpty() || methodPath.startsWith("/") ? methodPath : "/" + methodPath;
        final String joined = type + own;
        if (joined.isEmpty()) {
            return "/";
        }
        return joined.startsWith("/") ? joined : "/" + joined;
    }

    /**
     * The same endpoint with another type path.
     *
     * @param path the type path, e.g. of the implementing class
     * @return the endpoint
     */
    public HttpEndpoint withTypePath(final String path) {
        return new HttpEndpoint(method, path, methodPath, page);
    }

    private static String trimTrailingSlash(final String path) {
        String result = path;
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }
}
