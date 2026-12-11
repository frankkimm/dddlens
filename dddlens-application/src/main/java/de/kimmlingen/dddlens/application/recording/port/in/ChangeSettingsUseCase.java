package de.kimmlingen.dddlens.application.recording.port.in;

import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.recording.model.SettingsCommand;

/**
 * Writes the settings of the web UI into the section {@code ui} of the workspace file; everything else stays.
 */
public interface ChangeSettingsUseCase {

    /**
     * Saves the settings.
     *
     * @param command the settings with the fingerprint of the file the user saw
     * @return the settings now
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#FILE_CHANGED} if the file changed since
     */
    View.Settings execute(SettingsCommand command);
}
