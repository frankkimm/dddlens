package de.kimmlingen.dddlens.domain.diagram;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Layout engine of the PlantUML images.
 */
public enum ImageLayout {
    /** Graphviz loaded on demand through Maven, the same on every operating system. */
    GRAPHVIZ,
    /** Smetana, the Java port of Graphviz contained in PlantUML. */
    SMETANA,
    /** The Graphviz program {@code dot} installed on the machine. */
    GRAPHVIZ_LOCAL;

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
        return Arrays.stream(values()).map(ImageLayout::fileName).toList();
    }

    /**
     * Finds the value of a name in the configuration.
     *
     * @param value the name; case is ignored, {@code _} and {@code -} are the same
     * @return the value
     * @throws IllegalArgumentException for an unknown name; the message lists the allowed names
     */
    public static ImageLayout ofFileName(final String value) {
        for (final ImageLayout constant : values()) {
            if (value != null && constant.fileName().equals(value.trim().toLowerCase(Locale.ROOT).replace('_', '-'))) {
                return constant;
            }
        }
        throw new IllegalArgumentException(Choices.unknown(value, fileNames()));
    }
}
