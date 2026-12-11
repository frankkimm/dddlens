package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.diagrams.model.RendererCoordinates;
import de.kimmlingen.dddlens.application.diagrams.port.out.ImageRenderPort;
import de.kimmlingen.dddlens.application.diagrams.port.out.RendererProvisionPort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.diagram.ImageSettings;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;
import java.util.Set;

/**
 * Provision of the renderers for the acceptance tests: the renderer modules are on the test class path, so that the
 * tests need neither an installed artifact nor a repository. Renderers named as unavailable fail as an unresolvable
 * artifact would.
 */
final class ClasspathRenderers implements RendererProvisionPort {

    private final Set<String> unavailable;

    private final List<RendererCoordinates> provided = new ArrayList<>();

    /**
     * Creates the provision.
     *
     * @param unavailable names of renderers that cannot be provided
     */
    ClasspathRenderers(final Set<String> unavailable) {
        this.unavailable = Set.copyOf(unavailable);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ImageRenderPort provide(final RendererCoordinates coordinates, final ImageSettings settings) {
        provided.add(coordinates);
        if (unavailable.contains(coordinates.name())) {
            throw new DddlensException(DddlensException.RENDERER_UNAVAILABLE, "The renderer " + coordinates.name()
                + " is not available: could not resolve " + coordinates + " (repository central: connection refused)");
        }
        for (final ImageRenderPort renderer : ServiceLoader.load(ImageRenderPort.class)) {
            if (renderer.name().equals(coordinates.name())) {
                return renderer;
            }
        }
        throw new IllegalStateException("no renderer " + coordinates.name() + " on the test class path");
    }

    /**
     * Returns the renderers asked for.
     *
     * @return coordinates in the order of the requests
     */
    List<RendererCoordinates> provided() {
        return List.copyOf(provided);
    }
}
