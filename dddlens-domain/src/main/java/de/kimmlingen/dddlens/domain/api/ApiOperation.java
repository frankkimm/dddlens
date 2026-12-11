package de.kimmlingen.dddlens.domain.api;

import java.util.Locale;
import java.util.Objects;

/**
 * An operation of a specification of an interface.
 *
 * @param specification name of the specification it belongs to
 * @param operationId   its identifier in the specification; {@code null} if it has none
 * @param verb          the HTTP method in upper case
 * @param path          the path template with the base path of the specification, starting with {@code /}
 */
public record ApiOperation(String specification, String operationId, String verb, String path) {

    /**
     * Normalises the operation.
     *
     * @param specification not {@code null}
     * @param operationId   any; blank becomes {@code null}
     * @param verb          not {@code null}; upper case
     * @param path          not {@code null}; gets a leading slash
     */
    public ApiOperation {
        Objects.requireNonNull(specification, "specification");
        Objects.requireNonNull(verb, "verb");
        Objects.requireNonNull(path, "path");
        operationId = operationId == null || operationId.isBlank() ? null : operationId;
        verb = verb.toUpperCase(Locale.ROOT);
        path = path.startsWith("/") ? path : "/" + path;
    }

    /**
     * Identifies the operation within its specification.
     *
     * @return the identifier, or verb and path without one
     */
    public String id() {
        return operationId != null ? operationId : verb + " " + path;
    }
}
