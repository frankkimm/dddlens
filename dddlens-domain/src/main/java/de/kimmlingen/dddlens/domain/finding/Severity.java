package de.kimmlingen.dddlens.domain.finding;

/**
 * Severity of a finding, most severe first.
 */
public enum Severity {
    /** Stops the run. */
    ERROR,
    /** Reported; becomes an error in strict mode for selected categories. */
    WARNING,
    /** Informational hint. */
    INFO
}
