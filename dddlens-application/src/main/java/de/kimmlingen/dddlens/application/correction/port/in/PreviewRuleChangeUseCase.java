package de.kimmlingen.dddlens.application.correction.port.in;

import de.kimmlingen.dddlens.application.correction.model.RuleCommand;
import de.kimmlingen.dddlens.application.exploration.model.view.RuleChangeResult;

/**
 * Shows what a change of rules or parts would do to the types and the configuration file; nothing is written.
 */
public interface PreviewRuleChangeUseCase {

    /**
     * Previews a change.
     *
     * @param command the change
     * @return the rejection, or the types it matches and changes with the excerpt of the file
     */
    RuleChangeResult execute(RuleCommand command);
}
