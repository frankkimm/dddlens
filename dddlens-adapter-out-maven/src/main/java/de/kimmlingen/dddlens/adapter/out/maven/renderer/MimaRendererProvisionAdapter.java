package de.kimmlingen.dddlens.adapter.out.maven.renderer;

import de.kimmlingen.dddlens.application.diagrams.model.RendererCoordinates;
import de.kimmlingen.dddlens.application.diagrams.port.out.ImageRenderPort;
import de.kimmlingen.dddlens.application.diagrams.port.out.RendererProvisionPort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.workspace.model.RepositorySettings;
import de.kimmlingen.dddlens.application.workspace.port.out.ArtifactResolutionPort;
import de.kimmlingen.dddlens.domain.diagram.ImageIsolation;
import de.kimmlingen.dddlens.domain.diagram.ImageSettings;
import de.kimmlingen.dddlens.domain.diagram.ImageSource;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Provides renderers through Maven: resolves the renderer artifact with its libraries from the repositories of the
 * Maven settings, libraries in other versions replacing those of the renderer, and loads the renderer separated from
 * dddlens, by default in a JVM of its own, otherwise with a class loader of its own.
 */
public class MimaRendererProvisionAdapter implements RendererProvisionPort {

    private final ArtifactResolutionPort resolution;

    private final RepositorySettings repository;

    /**
     * Creates the provision.
     *
     * @param resolution resolution of artifacts
     * @param repository local repository and settings; {@link RepositorySettings#DEFAULT} for those of the user
     */
    public MimaRendererProvisionAdapter(final ArtifactResolutionPort resolution, final RepositorySettings repository) {
        this.resolution = Objects.requireNonNull(resolution, "resolution");
        this.repository = Objects.requireNonNull(repository, "repository");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ImageRenderPort provide(final RendererCoordinates coordinates, final ImageSettings settings) {
        final List<ArtifactCoordinate> managed = coordinates.managedVersions().stream()
            .map(ArtifactCoordinate::parse).toList();
        final AnalysisInput resolved;
        try {
            resolved = resolution.resolve(List.of(new ArtifactCoordinate(RendererCoordinates.GROUP,
                coordinates.artifactId(), coordinates.version())), managed, repository);
        } catch (final DddlensException e) {
            throw new DddlensException(DddlensException.RENDERER_UNAVAILABLE, "The renderer " + coordinates.name()
                + " is not available: could not resolve " + coordinates + " (" + e.getMessage() + ")", e);
        }
        final List<Path> libraries = new ArrayList<>(resolved.analysisEntries());
        libraries.addAll(resolved.classpath());
        return load(coordinates.name(), libraries, settings);
    }

    /**
     * Loads a renderer from its artifact and libraries.
     *
     * @param name      name of the renderer
     * @param libraries the renderer artifact and its libraries
     * @param settings  settings with the separation of the renderer
     * @return the renderer
     */
    static ImageRenderPort load(final String name, final List<Path> libraries, final ImageSettings settings) {
        final ImageRenderPort renderer = RendererMain.find(name, classLoader(libraries));
        if (settings.isolation() == ImageIsolation.IN_PROCESS) {
            return renderer;
        }
        final ImageSource source = renderer.source();
        return new RendererProcess(name, source, libraries);
    }

    /**
     * Creates the class loader of a renderer. Its parent is the class loader of dddlens, which provides the types of
     * the port; the libraries of the renderer stay invisible to dddlens and to the analysed project.
     */
    private static ClassLoader classLoader(final List<Path> libraries) {
        final List<URL> urls = new ArrayList<>();
        for (final Path library : libraries) {
            try {
                urls.add(library.toUri().toURL());
            } catch (final MalformedURLException e) {
                throw new DddlensException(DddlensException.RENDERER_UNAVAILABLE, "Invalid library " + library, e);
            }
        }
        return new URLClassLoader("dddlens-renderer", urls.toArray(URL[]::new),
            ImageRenderPort.class.getClassLoader());
    }
}
