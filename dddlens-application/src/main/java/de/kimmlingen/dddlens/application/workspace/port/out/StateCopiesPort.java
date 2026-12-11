package de.kimmlingen.dddlens.application.workspace.port.out;

import de.kimmlingen.dddlens.application.workspace.model.StateCopy;
import java.nio.file.Path;
import java.util.List;

/**
 * The copies of states of projects in the folder for copies of a workspace: listing them and removing them.
 */
public interface StateCopiesPort {

    /**
     * Lists the copies of states.
     *
     * @param checkouts folder for copies of the workspace
     * @return the copies; empty if there are none
     */
    List<StateCopy> list(Path checkouts);

    /**
     * Removes a copy with everything in it.
     *
     * @param copy the folder of the copy, as listed
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with {@code OUTPUT_FAILED} if it cannot be
     *         removed
     */
    void delete(Path copy);
}
