package de.kimmlingen.dddlens.domain.workspace;

import java.util.Objects;

/**
 * Where a description of interfaces of a frontend is read from.
 *
 * @param kind     a file, an artifact or an address
 * @param location the path relative to the workspace file, the Maven coordinate or the address
 */
public record ApiSource(Kind kind, String location) {

    /** Kinds of sources. */
    public enum Kind {
        /** A file, relative to the workspace file. */
        FILE,
        /** A Maven artifact whose {@code META-INF/openapi.yaml} holds the description. */
        ARTIFACT,
        /** An address the description is fetched from. */
        URL
    }

    /**
     * Validates the source.
     *
     * @param kind     not {@code null}
     * @param location not blank
     */
    public ApiSource {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(location, "location");
        if (location.isBlank()) {
            throw new IllegalArgumentException("location must not be blank");
        }
    }
}
