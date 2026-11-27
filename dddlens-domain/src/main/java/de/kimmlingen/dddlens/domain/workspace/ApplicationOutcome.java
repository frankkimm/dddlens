package de.kimmlingen.dddlens.domain.workspace;

/**
 * Outcome of documenting one application in a workspace run.
 */
public enum ApplicationOutcome {

    /** Documented without findings above information level. */
    SUCCESSFUL,

    /** Documented with warnings, without error findings. */
    WITH_FINDINGS,

    /** Not documented, or documented with error findings. */
    FAILED
}
