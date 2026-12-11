package de.kimmlingen.dddlens.application.diagrams.model;

import java.util.Objects;

/**
 * One diagram on the diagram page.
 *
 * @param section          heading of the section the diagram belongs to
 * @param title            title of the diagram
 * @param image            path of its image below the output directory; {@code null} if it could not be rendered
 * @param source           path of the text the image was rendered from; {@code null} if that text is not written
 * @param sourceLabel      name of the form of that text, e.g. {@code PlantUML}
 * @param alternativeImage path of the image of the other text form; {@code null} if there is none
 * @param alternativeLabel name of the other text form; {@code null} if there is no other image
 * @param interactive      path of the page that draws the diagram in the browser; {@code null} if there is none
 */
public record PageEntry(String section, String title, String image, String source, String sourceLabel,
        String alternativeImage, String alternativeLabel, String interactive) {

    /**
     * Validates the components.
     *
     * @param section          section; must not be {@code null}
     * @param title            title; must not be {@code null}
     * @param image            image or {@code null}
     * @param source           source or {@code null}
     * @param sourceLabel      label of the source; must not be {@code null}
     * @param alternativeImage image of the other text form or {@code null}
     * @param alternativeLabel label of the other text form; required with an alternative image
     * @param interactive      page drawing the diagram in the browser or {@code null}
     */
    public PageEntry {
        Objects.requireNonNull(section, "section");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(sourceLabel, "sourceLabel");
        if (alternativeImage != null) {
            Objects.requireNonNull(alternativeLabel, "alternativeLabel");
        }
    }

    /**
     * Creates an entry without an image of another text form and without a page drawing it in the browser.
     *
     * @param section     section
     * @param title       title
     * @param image       image or {@code null}
     * @param source      source or {@code null}
     * @param sourceLabel label of the source
     */
    public PageEntry(final String section, final String title, final String image, final String source,
            final String sourceLabel) {
        this(section, title, image, source, sourceLabel, null, null, null);
    }
}
