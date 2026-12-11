package de.kimmlingen.dddlens.application.workspace.port.out;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.nio.file.Path;

/**
 * Writes the entry page of a workspace run.
 */
public interface WorkspaceIndexPort {

    /**
     * Writes a page that lists every application of the workspace file in its order: the applications of the run
     * with their outcome and links to their outputs; for a run of selected applications the others and the system as
     * the page of an earlier run shows them, without one as not run in this run, with links to the outputs a
     * previous run left. The page is the same for the same result and the same files.
     *
     * @param directory folder of the workspace file
     * @param workspace all applications of the workspace file, also those not selected for the run
     * @param result    result of the run
     * @return the written page
     * @throws DddlensException with {@link DddlensException#OUTPUT_FAILED} if the page cannot be written
     */
    Path write(Path directory, Workspace workspace, WorkspaceResult result);
}
