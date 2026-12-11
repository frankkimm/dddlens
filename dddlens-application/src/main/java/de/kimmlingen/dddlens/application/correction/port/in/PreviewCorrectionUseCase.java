package de.kimmlingen.dddlens.application.correction.port.in;

import de.kimmlingen.dddlens.application.correction.model.CorrectionCommand;
import de.kimmlingen.dddlens.application.exploration.model.view.CorrectionResult;

/**
 * Shows what a correction would change in the configuration, or why it is not allowed; nothing is written.
 */
public interface PreviewCorrectionUseCase {

    /**
     * Previews a correction.
     *
     * @param command the correction
     * @return the rejection or the excerpt of the changed file
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#UNKNOWN_REFERENCE} for an unknown
     *     application, with {@link de.kimmlingen.dddlens.application.error.DddlensException#INVALID_CONFIGURATION}
     *     if the configuration is invalid
     */
    CorrectionResult execute(CorrectionCommand command);
}
