package de.kimmlingen.dddlens.worker.application.model;

import java.util.Objects;

/**
 * How the analysis of one application ended.
 *
 * @param application name of the application
 * @param finished    whether the analysis ran to its end
 * @param status      the status the web UI reports, {@code null} without one
 */
public record AnalysisOutcome(String application, boolean finished, String status) {

    /**
     * Requires the application.
     *
     * @param application name of the application
     * @param finished    whether the analysis ran to its end
     * @param status      the status
     */
    public AnalysisOutcome {
        Objects.requireNonNull(application, "application");
    }
}
