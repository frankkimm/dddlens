package de.kimmlingen.dddlens.application.recording.port.in;

import de.kimmlingen.dddlens.application.exploration.model.view.View;

/**
 * Loads the changes of the configuration of an application that are not committed yet.
 */
public interface LoadPendingChangesUseCase {

    /**
     * Loads the changes.
     *
     * @param application name of the application
     * @return the differences to the last commit
     */
    View.PendingChanges execute(String application);
}
