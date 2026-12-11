package de.kimmlingen.dddlens.application.wizard.port.in;

import de.kimmlingen.dddlens.application.wizard.model.Wizard;

/**
 * Fetches or builds an application, analyses it without configuration and writes its first configuration.
 */
public interface GenerateConfigurationUseCase {

    /**
     * Fetches or builds an application, analyses it without configuration and writes its first configuration.
     *
     * @param application name of the application
     * @param profile     profile to use; {@code null} lets the analysis choose
     * @return profile, coverage and open types, or why it failed
     */
    Wizard.Analysis execute(String application, String profile);
}
