package de.kimmlingen.dddlens.domain.workspace;

/**
 * Step in which documenting an application failed.
 */
public enum FailureStage {

    /** The configuration of the application is missing or invalid. */
    CONFIGURATION,

    /** The repository of the application could not be fetched or its copy has local changes. */
    FETCH,

    /** The build command failed or exceeded its time limit. */
    BUILD,

    /** The artifacts or the project could not be resolved. */
    RESOLUTION,

    /** The sources could not be compiled at all, or the requested classes are missing. */
    COMPILATION,

    /** Building the model or writing the outputs failed. */
    GENERATION,

    /** The outputs are written, but the model has error findings. */
    FINDINGS
}
