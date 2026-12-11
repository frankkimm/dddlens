package de.kimmlingen.dddlens.domain.api;

import java.util.Locale;
import java.util.Objects;

/**
 * An endpoint of a backend that serves HTTP requests.
 *
 * @param application name of the application in the workspace
 * @param verb        the HTTP method in upper case
 * @param path        the path template, normalised
 * @param adapter     qualified name of the inbound adapter that offers it
 * @param method      the method of the adapter that handles it
 * @param type        qualified name of the offered interface it belongs to: the interface the adapter implements,
 *                    or the adapter itself
 */
public record ApiEndpoint(String application, String verb, String path, String adapter, String method,
        String type) {

    /**
     * Normalises the endpoint.
     *
     * @param application not {@code null}
     * @param verb        not {@code null}
     * @param path        not {@code null}
     * @param adapter     not {@code null}
     * @param method      not {@code null}
     * @param type        {@code null} becomes the adapter
     */
    public ApiEndpoint {
        Objects.requireNonNull(application, "application");
        Objects.requireNonNull(verb, "verb");
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(adapter, "adapter");
        Objects.requireNonNull(method, "method");
        verb = verb.toUpperCase(Locale.ROOT);
        path = ApiPaths.normalise(path);
        type = type == null ? adapter : type;
    }

    /**
     * Creates an endpoint the adapter offers as an interface of its own.
     *
     * @param application name of the application
     * @param verb        the HTTP method
     * @param path        the path template
     * @param adapter     qualified name of the adapter
     * @param method      the method of the adapter
     */
    public ApiEndpoint(final String application, final String verb, final String path, final String adapter,
            final String method) {
        this(application, verb, path, adapter, method, null);
    }

    /**
     * Returns the simple name of the adapter.
     *
     * @return the name after the last dot
     */
    public String adapterName() {
        return adapter.substring(adapter.lastIndexOf('.') + 1);
    }
}
