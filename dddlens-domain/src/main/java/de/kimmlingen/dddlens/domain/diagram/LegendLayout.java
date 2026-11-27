package de.kimmlingen.dddlens.domain.diagram;

import java.util.List;

/**
 * Arrangement of the sections of a legend (roles, layers, modules).
 */
public enum LegendLayout {
    /** Sections side by side as columns. */
    HORIZONTAL,
    /** Sections one below the other. */
    VERTICAL;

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
        return Choices.fileNames(LegendLayout.class);
    }

    /**
     * Finds the value of a name in the configuration.
     *
     * @param value the name, case is ignored
     * @return the value
     * @throws IllegalArgumentException for an unknown name
     */
    public static LegendLayout ofFileName(final String value) {
        return Choices.of(LegendLayout.class, value);
    }
}
