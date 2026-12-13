package de.kimmlingen.dddlens.domain.source;

import java.util.Objects;

/**
 * A place in a file of a repository at a known state.
 *
 * @param repository address of the repository as written where it is named
 * @param ref        branch, tag or commit as named
 * @param commit     the commit fetched; {@code null} if not known
 * @param path       path of the file inside the repository
 * @param line       line from 1; 0 for the whole file
 */
public record SourceLocation(String repository, String ref, String commit, String path, int line) {

    /**
     * Validates.
     *
     * @param repository not blank
     * @param ref        {@code null} becomes empty
     * @param commit     {@code null} or blank becomes {@code null}
     * @param path       not {@code null}; backslashes become slashes, leading slashes are removed
     * @param line       negative becomes 0
     */
    public SourceLocation {
        if (repository == null || repository.isBlank()) {
            throw new IllegalArgumentException("a place in the sources needs a repository");
        }
        Objects.requireNonNull(path, "path");
        ref = ref == null ? "" : ref;
        commit = commit == null || commit.isBlank() ? null : commit;
        path = path.replace('\\', '/').replaceFirst("^/+", "");
        line = Math.max(0, line);
    }

    /**
     * Describes the place for people.
     *
     * @return e.g. {@code charts/order/templates/deployment.yaml:3 @ main}
     */
    public String place() {
        return path + (line > 0 ? ":" + line : "") + (ref.isEmpty() ? "" : " @ " + ref);
    }
}
