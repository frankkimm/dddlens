package de.kimmlingen.dddlens.application.history.port.in;

import de.kimmlingen.dddlens.application.exploration.model.view.View;

/**
 * Loads the difference of one file of a documented project between two states of the workspace.
 */
public interface LoadCodeDiffUseCase {

    /**
     * Loads the difference.
     *
     * @param application name of the application
     * @param from        the older state, a commit id of the workspace
     * @param to          the newer state, a commit id or {@code WORKING}
     * @param path        path of the file relative to the root of the repository of the project
     * @return the lines of the file, marked as unchanged, removed or added
     */
    View.CodeDiff execute(String application, String from, String to, String path);
}
