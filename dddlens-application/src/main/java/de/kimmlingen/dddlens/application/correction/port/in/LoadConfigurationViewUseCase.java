package de.kimmlingen.dddlens.application.correction.port.in;

import de.kimmlingen.dddlens.application.exploration.model.view.View;

/**
 * Loads rules, single assignments and parts of an application with how many types each takes.
 */
public interface LoadConfigurationViewUseCase {

    /**
     * Loads the configuration view.
     *
     * @param application name of the application
     * @return rules with hits and marks, single assignments and parts
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#UNKNOWN_REFERENCE} for an unknown
     *     application, with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#INVALID_CONFIGURATION} if the configuration
     *     is invalid
     */
    View.Configuration execute(String application);
}
