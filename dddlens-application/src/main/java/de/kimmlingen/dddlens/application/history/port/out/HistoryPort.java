package de.kimmlingen.dddlens.application.history.port.out;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

/**
 * Reads the history of files in the Git repository of a workspace.
 */
public interface HistoryPort {

    /**
     * Lists the commits of the current branch that changed, added or removed one of some paths, newest first.
     *
     * @param repository root of the repository
     * @param paths      files relative to the root
     * @param limit      at most this many commits
     * @param skip       commits to leave out first, for the next page
     * @return the commits; empty for a repository without commits
     */
    List<Commit> log(Path repository, List<String> paths, int limit, int skip);

    /**
     * Tells whether Git ignores a path, e.g. an output folder listed in {@code .gitignore}.
     *
     * @param repository root of the repository
     * @param path       file or folder relative to the root
     * @return {@code true} if it is ignored
     */
    boolean ignored(Path repository, String path);

    /**
     * A commit.
     *
     * @param id      full id
     * @param time    when it was committed
     * @param author  name of the author
     * @param subject first line of the message
     */
    record Commit(String id, Instant time, String author, String subject) {
    }
}
