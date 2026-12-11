package de.kimmlingen.dddlens.application.workspace.model;

import de.kimmlingen.dddlens.domain.workspace.RepositorySource;
import java.nio.file.Path;
import java.util.Objects;

/**
 * A copy of a repository at the requested state.
 *
 * @param source    repository and requested state as in the workspace file
 * @param directory folder of the copy
 * @param commit    full hash of the checked out commit
 * @param fetched   {@code false} if an existing copy was used without network access
 */
public record CheckedOutRepository(RepositorySource source, Path directory, String commit, boolean fetched) {

    /**
     * Checks the components.
     *
     * @param source    repository; required
     * @param directory folder; required
     * @param commit    hash; must not be blank
     * @param fetched   whether anything was fetched
     */
    public CheckedOutRepository {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(directory, "directory");
        if (commit == null || commit.isBlank()) {
            throw new IllegalArgumentException("commit must not be blank");
        }
        commit = commit.strip();
    }
}
