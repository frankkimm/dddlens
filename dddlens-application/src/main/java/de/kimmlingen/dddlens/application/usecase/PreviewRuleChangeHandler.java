package de.kimmlingen.dddlens.application.usecase;

import de.kimmlingen.dddlens.application.model.RuleCommand;
import de.kimmlingen.dddlens.application.model.view.RuleChangeResult;
import de.kimmlingen.dddlens.application.port.in.PreviewRuleChangeUseCase;
import de.kimmlingen.dddlens.application.service.RulesService;
import java.util.Objects;

/**
 * Previews a change of rules or parts.
 */
public class PreviewRuleChangeHandler implements PreviewRuleChangeUseCase {

    private final RulesService rules;

    /**
     * Creates the handler.
     *
     * @param rules rules and parts of applications
     */
    public PreviewRuleChangeHandler(final RulesService rules) {
        this.rules = Objects.requireNonNull(rules, "rules");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public RuleChangeResult execute(final RuleCommand command) {
        return rules.preview(command);
    }
}
