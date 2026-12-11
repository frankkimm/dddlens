package de.kimmlingen.dddlens.application.wizard.model;

/**
 * What may be chosen in the dialog of the operating system.
 */
public enum PathKind {
    /** A folder. */
    DIRECTORY,
    /** A YAML file. */
    YAML_FILE,
    /** A program, e.g. the Graphviz program dot. */
    PROGRAM
}
