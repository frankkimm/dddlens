package de.kimmlingen.dddlens.application.comparison.port.out;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Path;

/**
 * Reads the content of a workspace file that does not lie on disk as it is, e.g. the file of an earlier commit.
 */
public interface WorkspaceTextPort {

    /**
     * Reads the content as if it lay at the given place; relative paths are resolved against the folder of that
     * place.
     *
     * @param file where the workspace file lies or lay
     * @param text content of the workspace file
     * @return the workspace
     * @throws DddlensException with {@link DddlensException#INVALID_WORKSPACE} if the content is invalid
     */
    Workspace parse(Path file, String text);
}
