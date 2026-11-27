package de.kimmlingen.dddlens.domain.system;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Whether an external system already takes part in the system or is only planned.
 */
public enum SystemStatus {

    /** The system exists and is connected. */
    ACTIVE,

    /** The system is planned and not connected yet. */
    PLANNED;

    /**
     * Returns the name in configuration files and exports.
     *
     * @return the name in lower case
     */
    public String fileName() {
        return name().toLowerCase(Locale.ROOT);
    }

    /**
     * Finds a status by its name in configuration files.
     *
     * @param name the name, case and surrounding blanks do not matter
     * @return the status, empty if unknown or {@code null}
     */
    public static Optional<SystemStatus> ofFileName(final String name) {
        if (name == null) {
            return Optional.empty();
        }
        final String wanted = name.strip().toLowerCase(Locale.ROOT);
        return Arrays.stream(values()).filter(value -> value.fileName().equals(wanted)).findFirst();
    }

    /**
     * Lists the names of all states.
     *
     * @return the names, separated by comma
     */
    public static String fileNames() {
        return Arrays.stream(values()).map(SystemStatus::fileName).collect(Collectors.joining(", "));
    }
}
