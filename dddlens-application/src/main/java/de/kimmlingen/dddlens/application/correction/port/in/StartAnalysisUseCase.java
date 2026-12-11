package de.kimmlingen.dddlens.application.correction.port.in;

import de.kimmlingen.dddlens.application.exploration.model.view.View;

/**
 * Analyses an application of the open workspace without build and compares the proposal with its configuration;
 * the configuration stays as it is.
 */
public interface StartAnalysisUseCase {

    /**
     * Analyses an application.
     *
     * @param application name of the application
     * @return profile, agreement, deviations per type and proposed rules
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#UNKNOWN_REFERENCE} for an unknown
     *     application, with {@link de.kimmlingen.dddlens.application.error.DddlensException#INVALID_INPUT} without
     *     configuration or if it cannot be resolved
     */
    View.Analysis execute(String application);
}
