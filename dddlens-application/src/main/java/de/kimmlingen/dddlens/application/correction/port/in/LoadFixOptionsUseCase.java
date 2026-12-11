package de.kimmlingen.dddlens.application.correction.port.in;

import de.kimmlingen.dddlens.application.exploration.model.view.View;

/**
 * Loads what the user may do to correct the assignment of a type, with the values that are valid.
 */
public interface LoadFixOptionsUseCase {

    /**
     * Loads the options.
     *
     * @param application name of the application
     * @param type        qualified name of the type
     * @return roles that may be assigned, fields, aggregates, parts and whether a single assignment exists
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#UNKNOWN_REFERENCE} for an unknown
     *     application or type, with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#INVALID_CONFIGURATION} if the configuration
     *     is invalid
     */
    View.FixOptions execute(String application, String type);
}
