package de.kimmlingen.dddlens.domain.api;

import java.util.Objects;

/**
 * Which backend serves the calls of a frontend whose path starts with a prefix.
 *
 * @param prefix      the prefix of the path in the frontend, e.g. {@code /api/core}; normalised to a leading slash
 *                    and no trailing one
 * @param application name of the application in the workspace
 * @param rewrite     what replaces the prefix on the way to the backend, as {@code pathRewrite} of a proxy; empty
 *                    string to remove it, {@code null} to keep it
 */
public record PrefixMapping(String prefix, String application, String rewrite) {

    /**
     * Normalises the mapping.
     *
     * @param prefix      not {@code null}
     * @param application not {@code null}
     * @param rewrite     any
     */
    public PrefixMapping {
        Objects.requireNonNull(prefix, "prefix");
        Objects.requireNonNull(application, "application");
        prefix = ApiPaths.normalise(prefix);
        rewrite = rewrite == null ? null : rewrite.isBlank() ? "" : ApiPaths.normalise(rewrite);
    }

    /**
     * Tells whether a path starts with the prefix.
     *
     * @param path a normalised path
     * @return {@code true} if it is the prefix or lies below it
     */
    public boolean covers(final String path) {
        return "/".equals(prefix) || path.equals(prefix) || path.startsWith(prefix + "/");
    }

    /**
     * The path the backend receives.
     *
     * @param path a path the prefix covers
     * @return the path with the prefix replaced as the mapping says
     */
    public String forward(final String path) {
        if (rewrite == null || "/".equals(prefix)) {
            return path;
        }
        final String rest = path.substring(prefix.length());
        final String forwarded = rewrite + rest;
        return forwarded.isEmpty() ? "/" : ApiPaths.normalise(forwarded);
    }
}
