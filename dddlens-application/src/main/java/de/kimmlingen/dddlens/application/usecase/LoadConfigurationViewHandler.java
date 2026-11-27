package de.kimmlingen.dddlens.application.usecase;

import de.kimmlingen.dddlens.application.model.view.View;
import de.kimmlingen.dddlens.application.port.in.LoadConfigurationViewUseCase;
import de.kimmlingen.dddlens.application.service.RulesService;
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
