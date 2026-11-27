package de.kimmlingen.dddlens.domain.context;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Part of an application: an area, a subdomain or a bounded context, depending on the kind of the partition.
 *
 * @param name           name; letters (also umlauts), digits, blanks and {@code ._-()}
 * @param description    description; {@code null} if none
 * @param common         {@code true} for the common part (shared kernel) the other parts may use
 * @param classification own classification; {@code null} to inherit the one of the application
 * @param abbreviation   abbreviation in diagrams
 * @param implicit       {@code true} for the single implicit part of an application without declaration
 */
public record Partition(String name, String description, boolean common, Classification classification,
        String abbreviation, boolean implicit) {

    /** Allowed characters of a name. */
    public static final Pattern NAME = Pattern.compile("[\\p{L}\\p{N} ._()\\-]+");

    /**
     * Validates the components.
     *
     * @param name           not blank, only allowed characters
     * @param description    description or {@code null}; blank becomes {@code null}
     * @param common         common part
     * @param classification classification or {@code null}
     * @param abbreviation   abbreviation; {@code null} or blank becomes the file identifier in lower case
     * @param implicit       implicit
     */
    public Partition {
        if (name == null || name.isBlank() || !NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("invalid name of a part '" + name
                + "'; allowed are letters, digits, blanks and ._-()");
        }
        name = name.strip();
        description = description == null || description.isBlank() ? null : description.strip();
        abbreviation = abbreviation == null || abbreviation.isBlank() ? fileId(name).toLowerCase(Locale.ROOT)
            : abbreviation.strip();
    }

    /**
     * Returns the identifier of the part in file names: blanks become {@code -}, brackets are left out.
     *
     * @return the identifier, e.g. {@code Working-days-Holidays} for {@code Working days (Holidays)}
     */
    public String fileId() {
        return fileId(name);
    }

    /**
     * Returns the effective classification.
     *
     * @param application classification of the application, or {@code null}
     * @return the own classification, otherwise the one of the application
     */
    public Classification effectiveClassification(final Classification application) {
        return classification != null ? classification : application;
    }

    private static String fileId(final String name) {
        return name.strip().replaceAll("[()]", "").replaceAll("\\s+", "-").replaceAll("-{2,}", "-");
    }
}
