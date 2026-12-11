package de.kimmlingen.dddlens.application.wizard.usecase;

import de.kimmlingen.dddlens.application.wizard.model.Wizard;
import de.kimmlingen.dddlens.application.wizard.port.in.TestBuildCommandUseCase;
import de.kimmlingen.dddlens.application.wizard.service.WizardService;
import java.util.Objects;

/**
 * Tries a build command in a project folder before it goes into the workspace.
 */
public class TestBuildCommandHandler implements TestBuildCommandUseCase {

    private final WizardService wizard;

    /**
     * Creates the handler.
     *
     * @param wizard the wizard
     */
    public TestBuildCommandHandler(final WizardService wizard) {
        this.wizard = Objects.requireNonNull(wizard, "wizard");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Wizard.BuildTest execute(final String directory, final String command) {
        return wizard.testBuild(directory, command);
    }
}
