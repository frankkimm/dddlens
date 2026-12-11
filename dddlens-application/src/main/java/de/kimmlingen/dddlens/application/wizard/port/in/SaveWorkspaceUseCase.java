package de.kimmlingen.dddlens.application.wizard.port.in;

import de.kimmlingen.dddlens.application.wizard.model.Wizard;

/**
 * Writes the projects of the wizard into a new or an existing workspace file, completely or not at all.
 */
public interface SaveWorkspaceUseCase {

    /**
     * Writes the projects of the wizard into a new or an existing workspace file, completely or not at all.
     *
     * @param save the projects and whether to create a repository
     * @return the file and the added applications, or the problems
     */
    Wizard.Saved execute(Wizard.Save save);
}
