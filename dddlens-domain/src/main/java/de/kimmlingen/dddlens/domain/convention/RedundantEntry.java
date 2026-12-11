package de.kimmlingen.dddlens.domain.convention;

import java.util.Objects;

/**
 * An entry of the configuration a convention covers already; it can be left out without changing the model.
 *
 * @param section   section of the configuration, e.g. {@code rules} or {@code scope}
 * @param entry     the entry as text
 * @param coveredBy what covers it: the convention, or a rule of the profile
 */
public record RedundantEntry(String section, String entry, String coveredBy) implements Comparable<RedundantEntry> {

    /**
     * Checks the values.
     *
     * @param section   section; not {@code null}
     * @param entry     entry; not {@code null}
     * @param coveredBy what covers it; not {@code null}
     */
    public RedundantEntry {
        Objects.requireNonNull(section, "section");
        Objects.requireNonNull(entry, "entry");
        Objects.requireNonNull(coveredBy, "coveredBy");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public int compareTo(final RedundantEntry other) {
        final int bySection = section.compareTo(other.section);
        return bySection != 0 ? bySection : entry.compareTo(other.entry);
    }
}
