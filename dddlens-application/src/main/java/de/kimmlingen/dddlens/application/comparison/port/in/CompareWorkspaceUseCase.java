package de.kimmlingen.dddlens.application.comparison.port.in;

import de.kimmlingen.dddlens.application.comparison.model.WorkspaceDiff;
import de.kimmlingen.dddlens.application.error.DddlensException;

/**
 * Compares two states of a workspace kept in version control: the model export of each application and the system
 * overview. Only reads the repository; working copy, index and branch stay as they are.
 */
public interface CompareWorkspaceUseCase {

    /**
     * Compares the states, writes report and result as requested and checks the conditions.
     *
     * @param command workspace file, states, selection, conditions and output
     * @return one comparison per application, the comparison of the system overview, report and result
     * @throws DddlensException with {@link DddlensException#INVALID_INPUT} if the workspace lies in no repository, a
     *     state does not exist or an application is unknown, or with {@link DddlensException#INVALID_WORKSPACE} if
     *     the workspace file is invalid
     */
    WorkspaceDiff execute(CompareWorkspaceCommand command);
}
