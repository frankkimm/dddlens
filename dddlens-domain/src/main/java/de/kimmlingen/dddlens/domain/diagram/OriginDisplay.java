package de.kimmlingen.dddlens.domain.diagram;

import java.util.List;

/**
 * What the abbreviation in front of a class name tells about the origin of the class.
 */
public enum OriginDisplay {
    /** No abbreviation. */
    NONE,
    /** Layer only, e.g. {@code ⟦in⟧}. */
    LAYER,
    /** Module only, e.g. {@code ⟦aiw⟧}. */
    MODULE,
    /** Layer and module, e.g. {@code ⟦in:aiw⟧}. */
    BOTH,

    /** Abbreviation of the declared part of the application. */
    CONTEXT,

    /** Layer, module and part. */
    ALL;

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
        return Choices.fileNames(OriginDisplay.class);
    }

    /**
     * Finds the value of a name in the configuration.
     *
     * @param value the name, case is ignored
     * @return the value
     * @throws IllegalArgumentException for an unknown name
     */
    public static OriginDisplay ofFileName(final String value) {
        return Choices.of(OriginDisplay.class, value);
    }

    /**
     * Tells whether the layer is shown.
     *
     * @return {@code true} for {@link #LAYER}, {@link #BOTH} and {@link #ALL}
     */
    public boolean showsLayer() {
        return this == LAYER || this == BOTH || this == ALL;
    }

    /**
     * Tells whether the module is shown.
     *
     * @return {@code true} for {@link #MODULE}, {@link #BOTH} and {@link #ALL}
     */
    public boolean showsModule() {
        return this == MODULE || this == BOTH || this == ALL;
    }

    /**
     * Whether the part of the application is shown.
     *
     * @return {@code true} for {@link #CONTEXT} and {@link #ALL}
     */
    public boolean showsPart() {
        return this == CONTEXT || this == ALL;
    }
}
