package de.kimmlingen.dddlens.application.diagrams.model;

import java.util.Objects;

/**
 * Image of one diagram, or the reason why there is none.
 *
 * @param diagramId identifier of the diagram
 * @param svg       the image as SVG; {@code null} if it could not be rendered
 * @param error     why it could not be rendered; {@code null} for an image
 */
public record RenderedImage(String diagramId, String svg, String error) {

    /**
     * Validates that there is either an image or an error.
     *
     * @param diagramId identifier; must not be {@code null}
     * @param svg       image or {@code null}
     * @param error     error or {@code null}
     */
    public RenderedImage {
        Objects.requireNonNull(diagramId, "diagramId");
        if ((svg == null) == (error == null)) {
            throw new IllegalArgumentException("either an image or an error: " + diagramId);
        }
    }

    /**
     * Creates an image.
     *
     * @param diagramId identifier
     * @param svg       the SVG
     * @return the image
     */
    public static RenderedImage of(final String diagramId, final String svg) {
        return new RenderedImage(diagramId, svg, null);
    }

    /**
     * Creates the result of a diagram that could not be rendered.
     *
     * @param diagramId identifier
     * @param error     the reason
     * @return the result
     */
    public static RenderedImage failed(final String diagramId, final String error) {
        return new RenderedImage(diagramId, null, error);
    }

    /**
     * Tells whether there is an image.
     *
     * @return {@code true} with an image
     */
    public boolean rendered() {
        return svg != null;
    }
}
