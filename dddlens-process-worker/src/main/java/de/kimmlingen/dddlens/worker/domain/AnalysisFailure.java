package de.kimmlingen.dddlens.worker.domain;

import java.util.Objects;

/**
 * Why the analysis of an application failed; the process answers it with its error boundary.
 *
 * @param code    code of the error the process catches
 * @param message what went wrong
 */
public record AnalysisFailure(String code, String message) {

    /** Code of an analysis that did not finish; the model names it at its error event. */
    public static final String FAILED = "analyse-fehlgeschlagen";

    /**
     * Requires the code and takes a missing message as empty.
     *
     * @param code    code of the error
     * @param message what went wrong
     */
    public AnalysisFailure {
        Objects.requireNonNull(code, "code");
        message = message == null ? "" : message;
    }

    /**
     * The failure of the analysis of an application.
     *
     * @param application name of the application
     * @param status      the status the analysis ended with
     * @return the failure
     */
    public static AnalysisFailure of(final String application, final String status) {
        return new AnalysisFailure(FAILED, application + ": " + status);
    }
}
