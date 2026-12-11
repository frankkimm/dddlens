package de.kimmlingen.dddlens.application.exploration.port.in;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import java.nio.file.Path;

/**
 * Opens a workspace file for the web UI.
 */
public interface OpenWorkspaceUseCase {

    /**
     * Opens a workspace.
     *
     * @param workspaceFile the workspace file
     * @return the state of the opened workspace
     * @throws DddlensException with {@link DddlensException#INVALID_WORKSPACE} if the file is missing or invalid
     */
    View.Status execute(Path workspaceFile);
}
