package de.kimmlingen.dddlens.domain.api;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * An operation of a specification of an interface.
 *
 * @param specification name of the specification it belongs to
 * @param operationId   its identifier in the specification; {@code null} if it has none
 * @param verb          the HTTP method in upper case
 * @param path          the path template with the base path of the specification, starting with {@code /}
 * @param tags          the tags of the operation, which generators make the names of interfaces of
 */
public record ApiOperation(String specification, String operationId, String verb, String path, List<String> tags) {

    /**
     * Normalises the operation.
     *
     * @param specification not {@code null}
     * @param operationId   any; blank becomes {@code null}
     * @param verb          not {@code null}; upper case
     * @param path          not {@code null}; gets a leading slash
     * @param tags          {@code null} becomes empty
     */
    public ApiOperation {
        tags = tags == null ? List.of() : List.copyOf(tags);
        Objects.requireNonNull(specification, "specification");
        Objects.requireNonNull(verb, "verb");
        Objects.requireNonNull(path, "path");
        operationId = operationId == null || operationId.isBlank() ? null : operationId;
        verb = verb.toUpperCase(Locale.ROOT);
        path = path.startsWith("/") ? path : "/" + path;
    }

    /**
     * Creates an operation without tags.
     *
     * @param specification not {@code null}
     * @param operationId   any; blank becomes {@code null}
     * @param verb          not {@code null}; upper case
     * @param path          not {@code null}; gets a leading slash
     */
    public ApiOperation(final String specification, final String operationId, final String verb, final String path) {
        this(specification, operationId, verb, path, null);
    }

    /**
     * Tells whether a generator names the interface of the operation as given: after one of its tags with the
     * suffix {@code Api}, e.g. {@code OrdersApi} for the tag {@code orders}, apart from case and other characters
     * than letters and digits.
     *
     * @param simpleName the simple name of an interface
     * @return whether a tag leads to that name
     */
    public boolean taggedFor(final String simpleName) {
        final String wanted = simpleName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return tags.stream().anyMatch(tag -> (tag.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "") + "api")
            .equals(wanted));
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
