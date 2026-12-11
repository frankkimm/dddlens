package de.kimmlingen.dddlens.application.history.port.in;

import de.kimmlingen.dddlens.application.exploration.model.view.View;

/**
 * Loads the recorded states of an application or of the whole workspace from the Git repository of the
 * workspace.
 */
public interface LoadHistoryUseCase {

    /**
     * Loads a page of the history.
     *
     * @param application name of the application; {@code null} for the whole workspace
     * @param skip        states to leave out, for the next page
     * @param limit       states of the page
     * @return the states with their key figures, newest first
     */
    View.History execute(String application, int skip, int limit);
}
