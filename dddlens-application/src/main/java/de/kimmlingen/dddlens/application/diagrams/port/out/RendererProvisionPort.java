package de.kimmlingen.dddlens.application.diagrams.port.out;

import de.kimmlingen.dddlens.application.diagrams.model.RendererCoordinates;
import de.kimmlingen.dddlens.domain.diagram.ImageSettings;

/**
 * Provides a renderer of images: resolves its artifact with its libraries and loads it separated from dddlens.
 */
public interface RendererProvisionPort {

    /**
     * Provides a renderer.
     *
     * @param coordinates name and version of the renderer and versions of its libraries
     * @param settings    settings of the images, among them how the renderer is separated
     * @return the renderer
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#RENDERER_UNAVAILABLE} if the renderer cannot
     *     be resolved or started
     */
    ImageRenderPort provide(RendererCoordinates coordinates, ImageSettings settings);
}
