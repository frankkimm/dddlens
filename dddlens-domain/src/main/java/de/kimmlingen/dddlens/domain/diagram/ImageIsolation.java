package de.kimmlingen.dddlens.domain.diagram;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * How the renderers are separated from the build that runs dddlens.
 */
public enum ImageIsolation {
    /** In a JVM of their own, started for each run. */
    PROCESS,
    /** In the same JVM with a class loader of their own. */
    IN_PROCESS;

    /**
     * Returns the name in the configuration: the constant in lower case with hyphens.
     *
     * @return the name
     */
    public String fileName() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /**
     * Returns the names of all values in the configuration.
     *
     * @return the names in declaration order
     */
    public static List<String> fileNames() {
        return Arrays.stream(values()).map(ImageIsolation::fileName).toList();
    }

    /**
     * Finds the value of a name in the configuration.
     *
     * @param value the name; case is ignored, {@code _} and {@code -} are the same
     * @return the value
     * @throws IllegalArgumentException for an unknown name; the message lists the allowed names
     */
    public static ImageIsolation ofFileName(final String value) {
        for (final ImageIsolation constant : values()) {
            if (value != null && constant.fileName().equals(value.trim().toLowerCase(Locale.ROOT).replace('_', '-'))) {
                return constant;
            }
        }
        throw new IllegalArgumentException(Choices.unknown(value, fileNames()));
    }
}
