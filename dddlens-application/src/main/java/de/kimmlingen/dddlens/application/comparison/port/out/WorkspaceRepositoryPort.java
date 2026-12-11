package de.kimmlingen.dddlens.application.comparison.port.out;

import de.kimmlingen.dddlens.application.error.DddlensException;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Reads states of the version control repository a workspace lies in, without changing working copy, index or
 * branch.
 */
public interface WorkspaceRepositoryPort {

    /**
     * Finds the repository a directory belongs to.
     *
     * @param directory a directory inside the working copy
     * @return the root of the working copy; empty if the directory belongs to no repository
     * @throws DddlensException with {@link DddlensException#INVALID_INPUT} if the version control program is missing
     */
    Optional<Path> locate(Path directory);

    /**
     * Resolves a state to its commit.
     *
     * @param repository root of the working copy
     * @param ref        commit, branch, tag or another expression of the version control
     * @return the full commit id
     * @throws DddlensException with {@link DddlensException#INVALID_INPUT} if the state does not exist
     */
    String resolve(Path repository, String ref);

    /**
     * Names a file of the repository whose time of change moves with every new commit, checkout or reset, so that a
     * reader can notice them without asking the version control.
     *
     * @param repository root of the working copy
     * @return the file; empty if there is none
     */
    default Optional<Path> stateFile(final Path repository) {
        return Optional.empty();
    }

    /**
     * Reads a file of a commit.
     *
     * @param repository root of the working copy
     * @param commit     full commit id
     * @param path       path relative to the root, with {@code /} as separator
     * @return the content; empty if the commit has no such file
     */
    Optional<String> fileAt(Path repository, String commit, String path);
}
