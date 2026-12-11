package de.kimmlingen.dddlens.application.correction.port.in;

import de.kimmlingen.dddlens.application.correction.model.AccessCommand;
import de.kimmlingen.dddlens.application.exploration.model.view.CorrectionResult;

/**
 * Shows what setting the access of a port method to a table would change in the configuration, or why it is not
 * allowed; nothing is written.
 */
public interface PreviewAccessUseCase {

    /**
     * Previews the setting.
     *
     * @param command the setting
     * @return the rejection or the excerpt of the changed file
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#UNKNOWN_REFERENCE} for an unknown
     *     application or use case
     */
    CorrectionResult execute(AccessCommand command);
}
