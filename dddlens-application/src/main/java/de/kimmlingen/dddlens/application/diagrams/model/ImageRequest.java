package de.kimmlingen.dddlens.application.diagrams.model;

import java.util.Objects;

/**
 * Text of one diagram to render to an image.
 *
 * @param diagramId identifier of the diagram
 * @param text      diagram text in the form of the renderer
 */
public record ImageRequest(String diagramId, String text) {

    /**
     * Validates the components.
     *
     * @param diagramId identifier; must not be {@code null}
     * @param text      text; must not be {@code null}
     */
    public ImageRequest {
        Objects.requireNonNull(diagramId, "diagramId");
        Objects.requireNonNull(text, "text");
    }
}
