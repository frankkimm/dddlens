package de.kimmlingen.dddlens.domain.convention;

import java.util.Objects;

/**
 * An entry a convention adds to the configuration of a run, e.g. an ignored technical package.
 *
 * @param convention the convention
 * @param section    section of the configuration, e.g. {@code scope.ignorePackages}
 * @param entry      the entry as text, e.g. {@code ..mapper..}
 */
public record ConventionEntry(Convention convention, String section, String entry) {

    /**
     * Checks the values.
     *
     * @param convention the convention; not {@code null}
     * @param section    section; not {@code null}
     * @param entry      entry; not {@code null}
     */
    public ConventionEntry {
        Objects.requireNonNull(convention, "convention");
        Objects.requireNonNull(section, "section");
        Objects.requireNonNull(entry, "entry");
    }
}
