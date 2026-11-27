package de.kimmlingen.dddlens.domain.diagram;

import java.util.Objects;

/**
 * Diagram page: a Markdown page with one image of every diagram.
 *
 * @param enabled {@code true} if the page is written
 * @param source  text form whose images the page shows; sequence diagrams always show PlantUML
 * @param name    file name of the page
 */
public record PageSettings(boolean enabled, ImageSource source, String name) {

    /** Default file name of the page. */
    public static final String DEFAULT_NAME = "diagrams.md";

    /**
     * Applies the defaults.
     *
     * @param enabled {@code true} if the page is written
     * @param source  text form; {@code null} becomes {@link ImageSource#PLANTUML}
     * @param name    file name; {@code null} or blank becomes {@value #DEFAULT_NAME}; must not contain a path
     */
    public PageSettings {
        source = source == null ? ImageSource.PLANTUML : source;
        name = name == null || name.isBlank() ? DEFAULT_NAME : name.trim();
        if (name.contains("/") || name.contains("\\")) {
            throw new IllegalArgumentException("page name must be a file name: " + name);
        }
    }

    /**
     * Returns the page that is written once images are rendered: PlantUML images in {@value #DEFAULT_NAME}.
     *
     * @return the default page
     */
    public static PageSettings defaults() {
        return new PageSettings(true, null, null);
    }

    /**
     * Returns the settings without page.
     *
     * @return the disabled page
     */
    public static PageSettings disabled() {
        return new PageSettings(false, null, null);
    }

    /**
     * Returns a copy with another file name.
     *
     * @param newName file name
     * @return the copy
     */
    public PageSettings withName(final String newName) {
        return new PageSettings(enabled, source, Objects.requireNonNull(newName, "newName"));
    }
}
