package de.kimmlingen.dddlens.domain.export;

import java.util.Objects;

/**
 * Operation of an offered or used interface in a model export.
 *
 * @param name       method name
 * @param httpMethod HTTP method; {@code null} if the operation declares none
 * @param httpPath   HTTP path; {@code null} if the operation declares none
 */
public record ExportedOperation(String name, String httpMethod, String httpPath) {

    /**
     * Validates and normalises the components.
     *
     * @param name       not {@code null}
     * @param httpMethod method; blank becomes {@code null}
     * @param httpPath   path; blank becomes {@code null}
     */
    public ExportedOperation {
        Objects.requireNonNull(name, "name");
        httpMethod = httpMethod == null || httpMethod.isBlank() ? null : httpMethod;
        httpPath = httpPath == null || httpPath.isBlank() ? null : httpPath;
    }

    /**
     * Describes the operation with its HTTP method and path, e.g. {@code placeOrder (POST /orders)}.
     *
     * @return name and HTTP details if known
     */
    public String describe() {
        if (httpMethod == null && httpPath == null) {
            return name;
        }
        return name + " (" + (httpMethod == null ? "" : httpMethod) + (httpMethod != null && httpPath != null ? " "
            : "") + (httpPath == null ? "" : httpPath) + ")";
    }
}
