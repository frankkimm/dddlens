package de.kimmlingen.dddlens.application.correction.port.in;

import de.kimmlingen.dddlens.application.exploration.model.view.View;

/**
 * Loads the port methods through which a use case reaches a table, with the access each has to it, for setting the
 * access in the configuration.
 */
public interface LoadAccessOptionsUseCase {

    /**
     * Loads the methods.
     *
     * @param application name of the application
     * @param useCase     qualified name of the entry of the use case
     * @param table       name of the table
     * @return the methods with the fingerprint of the configuration
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#UNKNOWN_REFERENCE} for an unknown
     *     application or use case, with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#INVALID_CONFIGURATION} if the configuration
     *     is invalid
     */
    View.AccessOptions execute(String application, String useCase, String table);
}
