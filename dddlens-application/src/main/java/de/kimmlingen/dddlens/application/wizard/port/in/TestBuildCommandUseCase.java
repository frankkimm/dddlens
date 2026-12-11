package de.kimmlingen.dddlens.application.wizard.port.in;

import de.kimmlingen.dddlens.application.wizard.model.Wizard;

/**
 * Tries a build command in a project folder before it goes into the workspace.
 */
public interface TestBuildCommandUseCase {

    /**
     * Tries a build command in a project folder before it goes into the workspace.
     *
     * @param directory the project folder
     * @param command   the command
     * @return how it ended with its last lines
     */
    Wizard.BuildTest execute(String directory, String command);
}
