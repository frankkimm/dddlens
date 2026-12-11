package de.kimmlingen.dddlens.application.correction.port.in;

import de.kimmlingen.dddlens.application.exploration.model.view.View;

/**
 * Loads the result of the last analysis of an application in this session.
 */
public interface LoadAnalysisViewUseCase {

    /**
     * Loads the result.
     *
     * @param application name of the application
     * @return the result; marked as not run if the analysis has not run in this session
     */
    View.Analysis execute(String application);
}
