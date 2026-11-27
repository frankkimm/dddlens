package de.kimmlingen.dddlens.domain.wizard;

/**
 * Where the {@code dddlens.yaml} of a project lies.
 */
public enum ConfigPlace {

    /** In the documentation folder, next to the workspace file: the project folder stays untouched. */
    DOCUMENTATION,

    /** In the project folder, e.g. a file that is already there; only on the explicit choice of the user. */
    PROJECT
}
