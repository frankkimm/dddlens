package de.kimmlingen.dddlens.application.correction.port.in;

import de.kimmlingen.dddlens.application.correction.model.CorrectionCommand;
import de.kimmlingen.dddlens.application.exploration.model.view.CorrectionResult;

/**
 * Checks a correction and writes it into the configuration of the application, while the file still has the
 * content the user saw.
 */
public interface CorrectAssignmentUseCase {

    /**
     * Saves a correction.
     *
     * @param command the correction with the fingerprint of the file the user saw
     * @return the rejection, or the excerpt of the saved change with the new fingerprint
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#FILE_CHANGED} if the file changed since,
     *     with {@link de.kimmlingen.dddlens.application.error.DddlensException#INVALID_CONFIGURATION} if it is
     *     invalid
     */
    CorrectionResult execute(CorrectionCommand command);
}
