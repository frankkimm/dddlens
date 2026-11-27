package de.kimmlingen.dddlens.domain.diagram;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Text form an image is rendered from.
 */
public enum ImageSource {
    /** PlantUML text, image file {@code <id>.plantuml.svg}. */
    PLANTUML(".plantuml.svg"),
    /** nomnoml text, image file {@code <id>.svg}. */
    NOMNOML(".svg");

    private final String imageSuffix;

    ImageSource(final String imageSuffix) {
        this.imageSuffix = imageSuffix;
    }

    /**
     * Returns the suffix of the image file of a diagram.
     *
     * @return the suffix including the dot
     */
    public String imageSuffix() {
        return imageSuffix;
    }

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
        return Arrays.stream(values()).map(ImageSource::fileName).toList();
    }

    /**
     * Finds the value of a name in the configuration.
     *
     * @param value the name; case is ignored, {@code _} and {@code -} are the same
     * @return the value
     * @throws IllegalArgumentException for an unknown name; the message lists the allowed names
     */
    public static ImageSource ofFileName(final String value) {
        for (final ImageSource constant : values()) {
            if (value != null && constant.fileName().equals(value.trim().toLowerCase(Locale.ROOT).replace('_', '-'))) {
                return constant;
            }
        }
        throw new IllegalArgumentException(Choices.unknown(value, fileNames()));
    }
}
