package de.kimmlingen.dddlens.adapter.out.maven.renderer;

import de.kimmlingen.dddlens.application.diagrams.model.ImageRequest;
import de.kimmlingen.dddlens.application.diagrams.model.RenderedImage;
import de.kimmlingen.dddlens.application.diagrams.port.out.ImageRenderPort;
import de.kimmlingen.dddlens.domain.diagram.ImageSettings;
import de.kimmlingen.dddlens.domain.diagram.ImageSource;
import java.util.List;

/**
 * Renderer of the tests: wraps the text into an SVG element, fails for the text {@code fail}, breaks down for the text
 * {@code crash}, and writes into the images in which JVM it ran and with which background.
 */
public class FakeRenderer implements ImageRenderPort {

    /**
     * {@inheritDoc}.
     */
    @Override
    public String name() {
        return "fake";
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ImageSource source() {
        return ImageSource.NOMNOML;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<RenderedImage> render(final List<ImageRequest> requests, final ImageSettings settings) {
        if (requests.stream().anyMatch(request -> "crash".equals(request.text()))) {
            throw new IllegalStateException("broken renderer");
        }
        return requests.stream().map(request -> "fail".equals(request.text())
            ? RenderedImage.failed(request.diagramId(), "cannot read")
            : RenderedImage.of(request.diagramId(), "<svg>" + request.text() + " " + settings.background() + " "
                + ProcessHandle.current().pid() + "</svg>")).toList();
    }
}
