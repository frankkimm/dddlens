package de.kimmlingen.dddlens.adapter.out.maven.renderer;

import de.kimmlingen.dddlens.application.diagrams.model.ImageRequest;
import de.kimmlingen.dddlens.application.diagrams.model.RenderedImage;
import de.kimmlingen.dddlens.application.diagrams.model.RendererCoordinates;
import de.kimmlingen.dddlens.application.diagrams.port.out.ImageRenderPort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.workspace.model.RepositorySettings;
import de.kimmlingen.dddlens.application.workspace.port.out.ArtifactResolutionPort;
import de.kimmlingen.dddlens.domain.diagram.ImageBackground;
import de.kimmlingen.dddlens.domain.diagram.ImageIsolation;
import de.kimmlingen.dddlens.domain.diagram.ImageSettings;
import de.kimmlingen.dddlens.domain.diagram.ImageSource;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("MimaRendererProvisionAdapter")
class MimaRendererProvisionAdapterTest {

    private static final RendererCoordinates FAKE = new RendererCoordinates("fake", "1.0.0",
        List.of("net.sourceforge.plantuml:plantuml-mit:1.2025.9"));

    private static final List<ImageRequest> REQUESTS = List.of(new ImageRequest("a", "A"),
        new ImageRequest("b", "fail"));

    @Test
    @DisplayName("resolves the renderer with the replaced library versions and renders in a class loader of its own")
    void shouldRenderInProcess() throws URISyntaxException {
        final List<List<ArtifactCoordinate>> requested = new ArrayList<>();
        final ImageRenderPort renderer = new MimaRendererProvisionAdapter(resolution(requested),
            RepositorySettings.DEFAULT).provide(FAKE, settings(ImageIsolation.IN_PROCESS));

        final List<RenderedImage> images = renderer.render(REQUESTS, settings(ImageIsolation.IN_PROCESS));

        assertThat(requested).containsExactly(List.of(new ArtifactCoordinate("de.kimmlingen.dddlens",
            "dddlens-renderer-fake", "1.0.0")), List.of(new ArtifactCoordinate("net.sourceforge.plantuml",
                "plantuml-mit", "1.2025.9")));
        assertThat(images.get(0).svg()).isEqualTo("<svg>A TRANSPARENT " + ProcessHandle.current().pid() + "</svg>");
        assertThat(images.get(1).error()).isEqualTo("cannot read");
    }

    @Test
    @DisplayName("renders in a JVM of its own by default, with the files of the job")
    void shouldRenderInAJvmOfItsOwn() throws URISyntaxException {
        final ImageRenderPort renderer = new MimaRendererProvisionAdapter(resolution(new ArrayList<>()),
            RepositorySettings.DEFAULT).provide(FAKE, settings(ImageIsolation.PROCESS));

        final List<RenderedImage> images = renderer.render(REQUESTS, settings(ImageIsolation.PROCESS));

        assertThat(renderer).isInstanceOf(RendererProcess.class);
        assertThat(renderer.name()).isEqualTo("fake");
        assertThat(renderer.source()).isEqualTo(ImageSource.NOMNOML);
        assertThat(images.get(0).svg()).startsWith("<svg>A TRANSPARENT ")
            .doesNotContain(String.valueOf(ProcessHandle.current().pid()));
        assertThat(images.get(1).error()).isEqualTo("cannot read");
    }

    @Test
    @DisplayName("keeps the JVM of a renderer for the next job and starts a new one after a failure")
    void shouldKeepTheJvmForTheNextJob() throws URISyntaxException {
        final MimaRendererProvisionAdapter provision = new MimaRendererProvisionAdapter(resolution(new ArrayList<>()),
            RepositorySettings.DEFAULT);
        final List<ImageRequest> one = List.of(new ImageRequest("a", "A"));

        final String first = provision.provide(FAKE, settings(ImageIsolation.PROCESS))
            .render(one, settings(ImageIsolation.PROCESS)).getFirst().svg();
        final String second = provision.provide(FAKE, settings(ImageIsolation.PROCESS))
            .render(one, settings(ImageIsolation.PROCESS)).getFirst().svg();
        final ImageRenderPort renderer = provision.provide(FAKE, settings(ImageIsolation.PROCESS));

        assertThat(second).isEqualTo(first);
        assertThatThrownBy(() -> renderer.render(List.of(new ImageRequest("c", "crash")),
            settings(ImageIsolation.PROCESS))).isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("the renderer fake failed: broken renderer");
        assertThat(renderer.render(one, settings(ImageIsolation.PROCESS)).getFirst().svg()).isNotEqualTo(first);
    }

    @Test
    @DisplayName("names the renderer, its coordinates and the cause when it cannot be resolved")
    void shouldReportAnUnavailableRenderer() {
        final ArtifactResolutionPort failing = (analysis, classpath, repository) -> {
            throw new DddlensException(DddlensException.UNRESOLVABLE_ARTIFACTS, "connection refused");
        };

        assertThatThrownBy(() -> new MimaRendererProvisionAdapter(failing, RepositorySettings.DEFAULT)
            .provide(FAKE, settings(ImageIsolation.PROCESS)))
            .isInstanceOf(DddlensException.class)
            .hasMessageContaining("DDDLENS-009")
            .hasMessageContaining("The renderer fake is not available: could not resolve "
                + "de.kimmlingen.dddlens:dddlens-renderer-fake:1.0.0")
            .hasMessageContaining("connection refused");
    }

    @Test
    @DisplayName("reports a renderer that is not among the resolved libraries")
    void shouldReportAMissingRenderer() throws URISyntaxException {
        final List<Path> libraries = List.of(testClasses());

        assertThatThrownBy(() -> MimaRendererProvisionAdapter.load("other", libraries,
            settings(ImageIsolation.IN_PROCESS))).hasMessage("no renderer other on the class path");
    }

    private static ArtifactResolutionPort resolution(final List<List<ArtifactCoordinate>> requested)
            throws URISyntaxException {
        final Path classes = testClasses();
        return (analysis, classpath, repository) -> {
            requested.add(analysis);
            requested.add(classpath);
            return new AnalysisInput(List.of(classes), List.of());
        };
    }

    private static Path testClasses() throws URISyntaxException {
        return Path.of(FakeRenderer.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    }

    private static ImageSettings settings(final ImageIsolation isolation) {
        return new ImageSettings(Set.of(ImageSource.NOMNOML), null, ImageBackground.TRANSPARENT, null,
            Duration.ofSeconds(30), isolation);
    }
}
