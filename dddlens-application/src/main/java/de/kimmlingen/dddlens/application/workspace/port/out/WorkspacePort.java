package de.kimmlingen.dddlens.application.workspace.port.out;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Path;

/**
 * Reads a workspace file.
 */
public interface WorkspacePort {

    /**
     * Reads the workspace file and resolves relative paths against its folder.
     *
     * @param file the workspace file
     * @return the workspace
     * @throws DddlensException with {@link DddlensException#INVALID_WORKSPACE} if the file is missing or invalid; the
     *     message names line and column where known
     */
    Workspace load(Path file);
}
