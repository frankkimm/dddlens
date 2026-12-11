package de.kimmlingen.dddlens.application.correction.port.in;

import de.kimmlingen.dddlens.application.correction.model.AccessCommand;
import de.kimmlingen.dddlens.application.exploration.model.view.CorrectionResult;

/**
 * Writes the access of a port method to a table into the configuration of the application, while the file still has
 * the content the user saw.
 */
public interface SetAccessUseCase {

    /**
     * Saves the setting.
     *
     * @param command the setting with the fingerprint of the file the user saw
     * @return the rejection, or the excerpt of the saved change with the new fingerprint
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#FILE_CHANGED} if the file changed since
     */
    CorrectionResult execute(AccessCommand command);
}
