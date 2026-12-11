package de.kimmlingen.dddlens.application.correction.usecase;

import de.kimmlingen.dddlens.application.correction.port.in.LoadConfigurationViewUseCase;
import de.kimmlingen.dddlens.application.correction.service.RulesService;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import java.util.Objects;

/**
 * Loads the configuration view of an application.
 */
public class LoadConfigurationViewHandler implements LoadConfigurationViewUseCase {

    private final RulesService rules;

    /**
     * Creates the handler.
     *
     * @param rules rules and parts of applications
     */
    public LoadConfigurationViewHandler(final RulesService rules) {
        this.rules = Objects.requireNonNull(rules, "rules");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public View.Configuration execute(final String application) {
        return rules.configuration(application);
    }
}
