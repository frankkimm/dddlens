package de.kimmlingen.dddlens.application.diagrams.port.out;

import de.kimmlingen.dddlens.application.diagrams.model.ImageRequest;
import de.kimmlingen.dddlens.application.diagrams.model.RenderedImage;
import de.kimmlingen.dddlens.domain.diagram.ImageSettings;
import de.kimmlingen.dddlens.domain.diagram.ImageSource;
import java.util.List;

/**
 * Renders diagram texts of one form to SVG images. Implementations live in renderer artifacts that dddlens loads on
 * demand; they are found through the {@link java.util.ServiceLoader}.
 */
public interface ImageRenderPort {

    /**
     * Returns the name of the renderer, also the name of its artifact ({@code dddlens-renderer-<name>}).
     *
     * @return the name, e.g. {@code plantuml}
     */
    String name();

    /**
     * Returns the text form the renderer reads.
     *
     * @return the source
     */
    ImageSource source();

    /**
     * Renders texts to images. A text that cannot be rendered gives an image with an error; the others are rendered.
     *
     * @param requests texts to render
     * @param settings layout, background, time limit
     * @return one image per request, in the order of the requests
     */
    List<RenderedImage> render(List<ImageRequest> requests, ImageSettings settings);
}
