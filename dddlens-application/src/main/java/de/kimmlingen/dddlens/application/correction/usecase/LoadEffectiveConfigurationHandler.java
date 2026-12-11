package de.kimmlingen.dddlens.application.correction.usecase;

import de.kimmlingen.dddlens.application.correction.port.in.LoadEffectiveConfigurationUseCase;
import de.kimmlingen.dddlens.application.correction.service.RulesService;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import java.util.Objects;

/**
 * Loads the effective configuration of an application for the web UI.
 */
public class LoadEffectiveConfigurationHandler implements LoadEffectiveConfigurationUseCase {

    private final RulesService rules;

    /**
     * Creates the handler.
     *
     * @param rules rules and parts of applications, with the types read once
     */
    public LoadEffectiveConfigurationHandler(final RulesService rules) {
        this.rules = Objects.requireNonNull(rules, "rules");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public View.EffectiveConfiguration execute(final String application) {
        return rules.effective(application);
    }
}
