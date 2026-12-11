package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.diagrams.model.ImageRequest;
import de.kimmlingen.dddlens.application.diagrams.model.RenderedImage;
import de.kimmlingen.dddlens.application.diagrams.model.RendererCoordinates;
import de.kimmlingen.dddlens.application.diagrams.port.out.ImageRenderPort;
import de.kimmlingen.dddlens.application.diagrams.port.out.RendererProvisionPort;
import de.kimmlingen.dddlens.domain.diagram.ImageSettings;
import de.kimmlingen.dddlens.domain.diagram.ImageSource;
import java.util.List;
import java.util.Locale;

/**
 * Renderers for tests that check the texts of a run, not its images: every image is an empty SVG, written at once.
 * The images themselves are checked by the tests that render them.
 */
final class PlaceholderRenderers implements RendererProvisionPort {

    /**
     * {@inheritDoc}.
     */
    @Override
    public ImageRenderPort provide(final RendererCoordinates coordinates, final ImageSettings settings) {
        final ImageSource source = ImageSource.valueOf(coordinates.name().toUpperCase(Locale.ROOT));
        return new ImageRenderPort() {

            @Override
            public String name() {
                return coordinates.name();
            }

            @Override
            public ImageSource source() {
                return source;
            }

            @Override
            public List<RenderedImage> render(final List<ImageRequest> requests, final ImageSettings ignored) {
                return requests.stream().map(request -> new RenderedImage(request.diagramId(),
                    "<svg xmlns=\"http://www.w3.org/2000/svg\"/>", null)).toList();
            }
        };
    }
}
