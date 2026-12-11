package de.kimmlingen.dddlens.application.wizard.usecase;

import de.kimmlingen.dddlens.application.wizard.model.Wizard;
import de.kimmlingen.dddlens.application.wizard.port.in.SaveWorkspaceUseCase;
import de.kimmlingen.dddlens.application.wizard.service.WizardService;
import java.util.Objects;

/**
 * Writes the projects of the wizard into a new or an existing workspace file, completely or not at all.
 */
public class SaveWorkspaceHandler implements SaveWorkspaceUseCase {

    private final WizardService wizard;

    /**
     * Creates the handler.
     *
     * @param wizard the wizard
     */
    public SaveWorkspaceHandler(final WizardService wizard) {
        this.wizard = Objects.requireNonNull(wizard, "wizard");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Wizard.Saved execute(final Wizard.Save save) {
        return wizard.save(save);
    }
}
