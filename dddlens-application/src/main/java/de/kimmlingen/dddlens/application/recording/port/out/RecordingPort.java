package de.kimmlingen.dddlens.application.recording.port.out;

import de.kimmlingen.dddlens.domain.recording.RepositoryState;
import java.nio.file.Path;
import java.util.List;

/**
 * Records the outputs of a run in the Git repository of a workspace: only the given paths, with the hooks and
 * signature of the user, never other changes of the repository, never a push.
 */
public interface RecordingPort {

    /**
     * Returns the state of a repository.
     *
     * @param repository root of the repository
     * @return the state; {@link RepositoryState#NONE} if Git cannot be run there
     */
    RepositoryState state(Path repository);

    /**
     * Lists the changed, added and removed files below some paths.
     *
     * @param repository root of the repository
     * @param paths      files and folders, absolute or relative to the root
     * @return the changed files relative to the root, sorted
     */
    List<String> changes(Path repository, List<Path> paths);

    /**
     * Commits exactly some changed files; what else is changed or staged stays as it is.
     *
     * @param repository root of the repository
     * @param files      changed files relative to the root, as {@link #changes} lists them
     * @param message    the message
     * @return the id of the new commit
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#INVALID_INPUT} naming the output of Git, e.g.
     *     of a hook that rejected the commit
     */
    String commit(Path repository, List<String> files, String message);

    /**
     * Creates an empty Git repository in a folder, on the explicit choice of the user.
     *
     * @param directory the folder
     * @throws de.kimmlingen.dddlens.application.error.DddlensException if it cannot be created
     */
    void init(Path directory);
}
