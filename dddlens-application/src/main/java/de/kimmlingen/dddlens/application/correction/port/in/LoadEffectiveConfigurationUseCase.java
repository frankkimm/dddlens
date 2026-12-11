package de.kimmlingen.dddlens.application.correction.port.in;

import de.kimmlingen.dddlens.application.exploration.model.view.View;

/**
 * Loads what holds in a run of an application besides its file: the conventions with switch and effect, the entries
 * they add and the entries of the file they cover.
 */
public interface LoadEffectiveConfigurationUseCase {

    /**
     * Loads the effective configuration.
     *
     * @param application name of the application
     * @return conventions, added and covered entries
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#UNKNOWN_REFERENCE} for an unknown
     *     application, with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#INVALID_CONFIGURATION} if the configuration
     *     is invalid
     */
    View.EffectiveConfiguration execute(String application);
}
