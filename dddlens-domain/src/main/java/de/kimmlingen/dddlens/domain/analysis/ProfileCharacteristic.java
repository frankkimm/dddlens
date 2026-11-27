package de.kimmlingen.dddlens.domain.analysis;

import java.util.Objects;

/**
 * Characteristic of an architecture style that a profile checks, e.g. a framework-free domain package.
 *
 * @param name        short name, e.g. {@code framework-free domain}
 * @param mandatory   {@code true} if the profile only fits with this characteristic
 * @param fulfilled   {@code true} if the application shows it
 * @param explanation what was found, e.g. {@code 12 types in domain.. without framework references}
 * @param excluding   {@code true} if the profile does not fit at all without it, so that two profiles exclude each
 *                    other; only mandatory characteristics can exclude
 */
public record ProfileCharacteristic(String name, boolean mandatory, boolean fulfilled, String explanation,
        boolean excluding) {

    /**
     * Validates the characteristic.
     *
     * @param name        not blank
     * @param mandatory   any
     * @param fulfilled   any
     * @param explanation {@code null} becomes empty
     * @param excluding   only with {@code mandatory}
     */
    public ProfileCharacteristic {
        Objects.requireNonNull(name, "name");
        if (name.isBlank()) {
            throw new IllegalArgumentException("a characteristic needs a name");
        }
        if (excluding && !mandatory) {
            throw new IllegalArgumentException("only a mandatory characteristic can exclude: " + name);
        }
        explanation = explanation == null ? "" : explanation;
    }

    /**
     * Creates a characteristic that does not exclude.
     *
     * @param name        short name
     * @param mandatory   {@code true} if the profile only fits with it
     * @param fulfilled   {@code true} if the application shows it
     * @param explanation what was found
     */
    public ProfileCharacteristic(final String name, final boolean mandatory, final boolean fulfilled,
            final String explanation) {
        this(name, mandatory, fulfilled, explanation, false);
    }

    /**
     * Creates a mandatory characteristic without which the profile does not fit at all.
     *
     * @param name        short name
     * @param fulfilled   {@code true} if the application shows it
     * @param explanation what was found
     * @return the characteristic
     */
    public static ProfileCharacteristic excluding(final String name, final boolean fulfilled,
            final String explanation) {
        return new ProfileCharacteristic(name, true, fulfilled, explanation, true);
    }
}
