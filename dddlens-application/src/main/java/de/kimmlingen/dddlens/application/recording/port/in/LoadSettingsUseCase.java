package de.kimmlingen.dddlens.application.recording.port.in;

import de.kimmlingen.dddlens.application.exploration.model.view.View;

/**
 * Loads the settings of the web UI from the workspace file, with the state of its repository.
 */
public interface LoadSettingsUseCase {

    /**
     * Loads the settings.
     *
     * @return the settings
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#INVALID_WORKSPACE} if no workspace is open
     */
    View.Settings execute();
}
