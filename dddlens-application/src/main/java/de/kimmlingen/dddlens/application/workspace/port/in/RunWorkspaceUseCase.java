package de.kimmlingen.dddlens.application.workspace.port.in;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;

/**
 * Documents the applications of a workspace: builds, resolves and documents each application on its own and writes
 * an entry page. A failing application does not stop the others.
 */
public interface RunWorkspaceUseCase {

    /**
     * Runs the workspace.
     *
     * @param command workspace file, selection, options and progress observer
     * @return one result per application and the entry page
     * @throws DddlensException with {@link DddlensException#INVALID_WORKSPACE} if the workspace file or the selection
     *     is invalid; nothing is processed then
     */
    WorkspaceResult execute(RunWorkspaceCommand command);
}
