package de.kimmlingen.dddlens.domain.diagram;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Names of the values of a display option as written in the configuration: the constant in lower case.
 */
final class Choices {

    private Choices() {
    }

    /**
     * Returns the name of a constant in the configuration.
     *
     * @param constant the constant
     * @return the name in lower case
     */
    static String fileName(final Enum<?> constant) {
        return constant.name().toLowerCase(Locale.ROOT);
    }

    /**
     * Returns the names of all constants of an enum.
     *
     * @param type the enum
     * @param <E>  type of the enum
     * @return the names in declaration order
     */
    static <E extends Enum<E>> List<String> fileNames(final Class<E> type) {
        return Arrays.stream(type.getEnumConstants()).map(Choices::fileName).toList();
    }

    /**
     * Finds the constant of a name, ignoring case.
     *
     * @param type  the enum
     * @param value name in the configuration
     * @param <E>   type of the enum
     * @return the constant
     * @throws IllegalArgumentException if no constant has the name; the message lists the allowed names
     */
    static <E extends Enum<E>> E of(final Class<E> type, final String value) {
        for (final E constant : type.getEnumConstants()) {
            if (value != null && fileName(constant).equals(value.trim().toLowerCase(Locale.ROOT))) {
                return constant;
            }
        }
        throw new IllegalArgumentException(unknown(value, fileNames(type)));
    }

    /**
     * Returns the message for an unknown value.
     *
     * @param value   the value
     * @param allowed allowed values
     * @return the message
     */
    static String unknown(final String value, final List<String> allowed) {
        return "unknown value '" + value + "'; expected one of " + String.join(", ", allowed);
    }
}
