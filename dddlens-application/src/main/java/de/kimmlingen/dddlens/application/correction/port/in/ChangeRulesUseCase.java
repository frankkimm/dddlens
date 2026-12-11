package de.kimmlingen.dddlens.application.correction.port.in;

import de.kimmlingen.dddlens.application.correction.model.RuleCommand;
import de.kimmlingen.dddlens.application.exploration.model.view.RuleChangeResult;

/**
 * Checks a change of rules or parts and writes it into the configuration of the application, while the file still
 * has the content the user saw.
 */
public interface ChangeRulesUseCase {

    /**
     * Saves a change.
     *
     * @param command the change with the fingerprint of the file the user saw
     * @return the rejection, or what the saved change does with the new fingerprint
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#FILE_CHANGED} if the file changed since
     */
    RuleChangeResult execute(RuleCommand command);
}
