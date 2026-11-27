package de.kimmlingen.dddlens.domain.context;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Strategic classification of a part of the domain: core domain, supporting subdomain or generic subdomain. dddlens
 * never derives it from the code; it is declared.
 */
public enum Classification {

    /** Core domain: what sets the organisation apart. */
    CORE,

    /** Supporting subdomain: needed, specific, but not distinguishing. */
    SUPPORTING,

    /** Generic subdomain: solved the same way everywhere, could be bought. */
    GENERIC;

    /**
     * Returns the name in configuration files and exports.
     *
     * @return the name in lower case, e.g. {@code core}
     */
    public String fileName() {
        return name().toLowerCase(Locale.ROOT);
    }

    /**
     * Finds a classification by its name in configuration files.
     *
     * @param name the name, case and surrounding blanks do not matter
     * @return the classification, empty if unknown or {@code null}
     */
    public static Optional<Classification> ofFileName(final String name) {
        if (name == null) {
            return Optional.empty();
        }
        final String wanted = name.strip().toLowerCase(Locale.ROOT);
        return Arrays.stream(values()).filter(value -> value.fileName().equals(wanted)).findFirst();
    }

    /**
     * Lists the names of all classifications.
     *
     * @return the names, separated by comma
     */
    public static String fileNames() {
        return Arrays.stream(values()).map(Classification::fileName).collect(Collectors.joining(", "));
    }
}
