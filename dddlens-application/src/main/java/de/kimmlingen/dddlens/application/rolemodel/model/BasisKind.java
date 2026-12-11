package de.kimmlingen.dddlens.application.rolemodel.model;

import java.util.Locale;

/**
 * Where the classes of a run come from.
 */
public enum BasisKind {

    /** Artifacts resolved from the repository, as before; not named in the outputs. */
    CLASSES_REPOSITORY,

    /** Output directories of the running Maven build; not named in the outputs. */
    CLASSES_BUILD,

    /** Compiled classes in the project directory ({@code target/classes}). */
    CLASSES_PROJECT,

    /** Sources of the project, compiled by dddlens into a temporary folder. */
    SOURCES;

    /**
     * Whether reports and exports name this basis; the two earlier ways stay unchanged.
     *
     * @return {@code true} for the classes of a project directory and for sources
     */
    public boolean named() {
        return this == CLASSES_PROJECT || this == SOURCES;
    }

    /**
     * Name in exports, e.g. {@code classes-project}.
     *
     * @return lower-case name with hyphens
     */
    public String fileName() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
