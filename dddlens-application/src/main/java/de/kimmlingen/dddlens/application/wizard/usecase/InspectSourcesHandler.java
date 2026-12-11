package de.kimmlingen.dddlens.application.wizard.usecase;

import de.kimmlingen.dddlens.application.wizard.model.Wizard;
import de.kimmlingen.dddlens.application.wizard.port.in.InspectSourcesUseCase;
import de.kimmlingen.dddlens.application.wizard.service.WizardService;
import java.util.Objects;

/**
 * Looks at the documentation folder and the projects of the wizard without changing anything.
 */
public class InspectSourcesHandler implements InspectSourcesUseCase {

    private final WizardService wizard;

    /**
     * Creates the handler.
     *
     * @param wizard the wizard
     */
    public InspectSourcesHandler(final WizardService wizard) {
        this.wizard = Objects.requireNonNull(wizard, "wizard");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Wizard.Inspection execute(final Wizard.Sources sources) {
        return wizard.inspect(sources);
    }
}
