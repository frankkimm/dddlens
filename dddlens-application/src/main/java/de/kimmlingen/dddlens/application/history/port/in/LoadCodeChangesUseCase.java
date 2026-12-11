package de.kimmlingen.dddlens.application.history.port.in;

import de.kimmlingen.dddlens.application.exploration.model.view.View;

/**
 * Loads the changes of the code of the documented projects between two states of the workspace.
 */
public interface LoadCodeChangesUseCase {

    /**
     * Loads the changes.
     *
     * @param application name of the application; {@code null} for all
     * @param from        the older state, a commit id of the workspace
     * @param to          the newer state, a commit id or {@code WORKING}
     * @return the commits and changed files per application
     */
    View.CodeChanges execute(String application, String from, String to);
}
