package de.kimmlingen.dddlens.domain.system;

import java.util.Locale;
import java.util.Objects;

/**
 * A system that boxes belong to, as the legend shows it.
 *
 * @param system its name, e.g. the name of a product system of the catalogue
 * @param title  how people read it: the title of its entry in the catalogue, else its name
 * @param origin where the name comes from
 * @param color  its color
 */
public record SystemMembership(String system, String title, Origin origin, SystemColor color) {

    /**
     * Validates.
     *
     * @param system not blank
     * @param title  {@code null} or blank becomes the name
     * @param origin not {@code null}
     * @param color  not {@code null}
     */
    public SystemMembership {
        if (system == null || system.isBlank()) {
            throw new IllegalArgumentException("a system needs a name");
        }
        title = title == null || title.isBlank() ? system : title;
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(color, "color");
    }

    /** Where the name of the system comes from. */
    public enum Origin {
        /** The workspace names it. */
        WORKSPACE,
        /** Only the catalogue names it. */
        CATALOG;

        /**
         * The name in the exports.
         *
         * @return e.g. {@code workspace}
         */
        public String label() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
