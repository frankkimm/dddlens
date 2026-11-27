package de.kimmlingen.dddlens.domain.diagram;

import java.util.List;

/**
 * Which versions the footer of a diagram names.
 */
public enum VersionDisplay {
    /** No footer. */
    NONE,
    /** Name and version of the application. */
    PROJECT,
    /** Version of dddlens. */
    DDDLENS,
    /** Application and dddlens. */
    BOTH;

    /**
     * Returns the name in the configuration.
     *
     * @return the name in lower case
     */
    public String fileName() {
        return Choices.fileName(this);
    }

    /**
     * Returns the names of all values in the configuration.
     *
     * @return the names
     */
    public static List<String> fileNames() {
        return Choices.fileNames(VersionDisplay.class);
    }

    /**
     * Finds the value of a name in the configuration.
     *
     * @param value the name, case is ignored
     * @return the value
     * @throws IllegalArgumentException for an unknown name
     */
    public static VersionDisplay ofFileName(final String value) {
        return Choices.of(VersionDisplay.class, value);
    }

    /**
     * Tells whether the application is named.
     *
     * @return {@code true} for {@link #PROJECT} and {@link #BOTH}
     */
    public boolean showsProject() {
        return this == PROJECT || this == BOTH;
    }

    /**
     * Tells whether the version of dddlens is named.
     *
     * @return {@code true} for {@link #DDDLENS} and {@link #BOTH}
     */
    public boolean showsDddlens() {
        return this == DDDLENS || this == BOTH;
    }
}
