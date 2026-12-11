package de.kimmlingen.dddlens.application.wizard.port.in;

import de.kimmlingen.dddlens.application.wizard.model.Wizard;

/**
 * Looks at the documentation folder and the projects of the wizard without changing anything.
 */
public interface InspectSourcesUseCase {

    /**
     * Looks at the documentation folder and the projects of the wizard without changing anything.
     *
     * @param sources the folder and the project folders or Git URLs
     * @return what was found, with proposed values per project
     */
    Wizard.Inspection execute(Wizard.Sources sources);
}
