package de.kimmlingen.dddlens.application.history.port.out;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Reads the changes of the code of a documented project between two of its commits, without changing working copy,
 * index or branch.
 */
public interface CodeChangesPort {

    /**
     * Lists the commits and the changed files between two commits of a repository.
     *
     * @param repository root of the repository of the project
     * @param from       the older commit
     * @param to         the newer commit
     * @param limit      at most this many commits
     * @return the commits newest first and the files changed in total
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#UNKNOWN_REFERENCE} if a commit is not in
     *     the repository, e.g. not fetched yet
     */
    Changes between(Path repository, String from, String to, int limit);

    /**
     * The changes between two commits.
     *
     * @param commits the commits after the older one up to the newer one, newest first
     * @param more    {@code true} if further commits were left out
     * @param files   the files changed in total, sorted by path
     */
    record Changes(List<HistoryPort.Commit> commits, boolean more, List<FileChange> files) {

        /**
         * Copies the lists.
         *
         * @param commits not {@code null}
         * @param more    any
         * @param files   not {@code null}
         */
        public Changes {
            commits = List.copyOf(Objects.requireNonNull(commits, "commits"));
            files = List.copyOf(Objects.requireNonNull(files, "files"));
        }
    }

    /**
     * A file changed between two commits.
     *
     * @param path    path relative to the root, with {@code /}
     * @param added   lines added; {@code null} for a binary file
     * @param removed lines removed; {@code null} for a binary file
     */
    record FileChange(String path, Integer added, Integer removed) {
    }
}
