package de.kimmlingen.dddlens.domain.workspace;

import java.util.regex.Pattern;

/**
 * The name of the system an application, a frontend or an external system belongs to, e.g. the product system of a
 * software catalogue: letters, digits and {@code . _ -}, like the name of an application.
 */
public final class SystemName {

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9._\\-]+");

    private SystemName() {
    }

    /**
     * Checks and normalises the name of a system.
     *
     * @param value the name; {@code null} or blank for none
     * @param owner what it belongs to, for the message
     * @return the stripped name, or {@code null} for none
     * @throws IllegalArgumentException for a name with other characters
     */
    public static String checked(final String value, final String owner) {
        if (value == null || value.isBlank()) {
            return null;
        }
        final String stripped = value.strip();
        if (!NAME.matcher(stripped).matches() || ".".equals(stripped) || "..".equals(stripped)) {
            throw new IllegalArgumentException("invalid system '" + stripped + "' of " + owner
                + "; allowed are letters, digits and . _ -");
        }
        return stripped;
    }
}
