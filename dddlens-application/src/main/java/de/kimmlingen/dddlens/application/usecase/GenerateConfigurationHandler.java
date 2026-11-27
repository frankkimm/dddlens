package de.kimmlingen.dddlens.application.usecase;

import de.kimmlingen.dddlens.application.model.Wizard;
import de.kimmlingen.dddlens.application.port.in.GenerateConfigurationUseCase;
import de.kimmlingen.dddlens.application.service.WizardService;
import java.util.Objects;

/**
 * Fetches or builds an application, analyses it without configuration and writes its first configuration.
 */
public class GenerateConfigurationHandler implements GenerateConfigurationUseCase {

    private final WizardService wizard;

    /**
     * Creates the handler.
     *
     * @param wizard the wizard
     */
    public GenerateConfigurationHandler(final WizardService wizard) {
        this.wizard = Objects.requireNonNull(wizard, "wizard");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Wizard.Analysis execute(final String application, final String profile) {
        return wizard.generate(application, profile);
    }
}
