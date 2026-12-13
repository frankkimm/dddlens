package de.kimmlingen.dddlens.application.diagrams.service;

import de.kimmlingen.dddlens.application.diagrams.model.ImageRequest;
import de.kimmlingen.dddlens.application.diagrams.model.ModelImage;
import de.kimmlingen.dddlens.application.diagrams.model.RenderedImage;
import de.kimmlingen.dddlens.application.diagrams.model.RendererCoordinates;
import de.kimmlingen.dddlens.application.diagrams.port.out.ImageCachePort;
import de.kimmlingen.dddlens.application.diagrams.port.out.ImageRenderPort;
import de.kimmlingen.dddlens.application.diagrams.port.out.RendererProvisionPort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.workspace.model.WorkProgress;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.diagram.DiagramKind;
import de.kimmlingen.dddlens.domain.diagram.DiagramSpec;
import de.kimmlingen.dddlens.domain.diagram.ImageBackground;
import de.kimmlingen.dddlens.domain.diagram.ImageSettings;
import de.kimmlingen.dddlens.domain.diagram.ImageSource;
import de.kimmlingen.dddlens.domain.diagram.Sequence;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.output.Document;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ImageRenderingService")
class ImageRenderingServiceTest {

    private static final Diagram OVERVIEW = new Diagram(new DiagramSpec("overview", DiagramKind.DOMAIN_OVERVIEW,
        "Overview", List.of()), "[A]", "@startuml\nclass A\n@enduml\n", null);

    private static final Diagram BROKEN = new Diagram(new DiagramSpec("aggregate-B", DiagramKind.DOMAIN_AGGREGATE,
        "B", List.of()), "[B]", "@startuml\nbroken\n@enduml\n", null);

    private static final Diagram SEQUENCE = new Diagram(Diagram.of(new DiagramSpec("sequence-place",
        DiagramKind.SEQUENCE, "Place", List.of()), new Sequence()).spec(), "", "@startuml\nA -> B\n@enduml\n", null,
        new Sequence());

    private final List<String> provided = new ArrayList<>();

    private final List<String> rendered = new ArrayList<>();

    @Test
    @DisplayName("provides no renderer without the format svg and removes the images of earlier runs")
    void shouldRenderNothingWithoutSvg() {
        final ImageRenderingService.ImageOutcome outcome = service(Set.of()).render(List.of(OVERVIEW),
            List.of("nomnoml", "plantuml"), settings(ImageSource.PLANTUML, ImageSource.NOMNOML), diagram -> "domain");

        assertThat(provided).isEmpty();
        assertThat(outcome.images()).isEmpty();
        assertThat(outcome.obsolete()).containsExactlyInAnyOrder("domain/overview.plantuml.svg", "domain/overview.svg");
    }

    @Test
    @DisplayName("renders the selected forms only, names the files after the form, sequences in PlantUML only")
    void shouldRenderTheSelectedForms() {
        final ImageRenderingService service = service(Set.of());

        final ImageRenderingService.ImageOutcome outcome = service.render(List.of(OVERVIEW, SEQUENCE),
            List.of("svg"), settings(ImageSource.PLANTUML, ImageSource.NOMNOML), diagram -> diagram.spec().kind()
                == DiagramKind.SEQUENCE ? "sequences" : "domain");

        assertThat(provided).as("replaced libraries reach the PlantUML renderer only").containsExactly(
            "de.kimmlingen.dddlens:dddlens-renderer-plantuml:1.0 [net.sourceforge.plantuml:plantuml-mit:1.2025.9]",
            "de.kimmlingen.dddlens:dddlens-renderer-nomnoml:1.0 []");
        assertThat(outcome.images()).extracting(Document::fileName).containsExactly("domain/overview.plantuml.svg",
            "sequences/sequence-place.plantuml.svg", "domain/overview.svg");
        assertThat(rendered).contains("nomnoml:[A]" + ImageRenderingService.WHITE_NOMNOML);
        assertThat(outcome.findings()).isEmpty();
        assertThat(outcome.obsolete()).isEmpty();

        service.render(List.of(OVERVIEW), List.of("svg"), settings(ImageSource.PLANTUML), diagram -> "");
        assertThat(provided).as("renderers are kept for further runs").hasSize(2);
    }

    @Test
    @DisplayName("reports a diagram that cannot be rendered, keeps the others and removes its earlier image")
    void shouldReportAFailedDiagram() {
        final ImageRenderingService.ImageOutcome outcome = service(Set.of()).render(List.of(OVERVIEW, BROKEN),
            List.of("svg"), settings(ImageSource.PLANTUML), diagram -> "domain");

        assertThat(outcome.images()).extracting(Document::fileName).containsExactly("domain/overview.plantuml.svg");
        assertThat(outcome.findings()).singleElement().satisfies(finding -> {
            assertThat(finding.category()).isEqualTo(FindingCategory.IMAGE_NOT_RENDERED);
            assertThat(finding.message()).isEqualTo("DDDLENS-114 aggregate-B: no image was rendered: broken text");
        });
        assertThat(outcome.obsolete()).contains("domain/aggregate-B.plantuml.svg", "domain/overview.svg");
    }

    @Test
    @DisplayName("reports a renderer that is not available once and still renders the other form")
    void shouldReportAnUnavailableRenderer() {
        final ImageRenderingService.ImageOutcome outcome = service(Set.of("plantuml")).render(List.of(OVERVIEW),
            List.of("svg"), settings(ImageSource.PLANTUML, ImageSource.NOMNOML), diagram -> "");

        assertThat(outcome.findings()).singleElement().satisfies(finding -> assertThat(finding.message())
            .isEqualTo("DDDLENS-114 renderer plantuml: no image was rendered: DDDLENS-009 not resolvable"));
        assertThat(outcome.images()).extracting(Document::fileName).containsExactly("overview.svg");
        assertThat(outcome.obsolete()).containsExactly("overview.plantuml.svg");
    }

    @Test
    @DisplayName("keeps the transparent background of nomnoml texts")
    void shouldKeepTransparentNomnoml() {
        service(Set.of()).render(List.of(OVERVIEW), List.of("svg"), new ImageSettings(Set.of(ImageSource.NOMNOML),
            null, ImageBackground.TRANSPARENT, null, null, null), diagram -> "");

        assertThat(rendered).containsExactly("nomnoml:[A]");
    }

    @Test
    @DisplayName("names each image before it is rendered when somebody follows the progress, and ends with the total")
    void shouldReportTheProgressImageByImage() {
        final List<String> progress = new ArrayList<>();
        final WorkProgress receiver = (done, total, item) -> progress.add(done + "/" + total + " " + item);

        final ImageRenderingService.ImageOutcome outcome = WorkProgress.with(receiver, () -> service(Set.of())
            .render(List.of(OVERVIEW, BROKEN), List.of("svg"), settings(ImageSource.PLANTUML, ImageSource.NOMNOML),
                diagram -> ""));

        assertThat(progress).containsExactly("0/4 Overview", "1/4 B", "2/4 Overview", "3/4 B", "4/4 null");
        assertThat(outcome.images()).extracting(Document::fileName).containsExactly("overview.plantuml.svg",
            "overview.svg", "aggregate-B.svg");
        assertThat(outcome.findings()).hasSize(1);
    }

    @Test
    @DisplayName("renders nothing without images, removes nothing and shows the images of earlier runs that exist")
    void shouldKeepTheImagesOfEarlierRuns(@TempDir final Path output) throws Exception {
        Files.writeString(output.resolve("overview.svg"), "<svg/>");

        final ImageRenderingService.ImageOutcome outcome = ImageRenderingService.withoutImages(() -> service(Set.of())
            .render(List.of(OVERVIEW, BROKEN), List.of("svg"), settings(ImageSource.PLANTUML, ImageSource.NOMNOML),
                diagram -> ""));

        assertThat(provided).isEmpty();
        assertThat(rendered).isEmpty();
        assertThat(outcome.images()).isEmpty();
        assertThat(outcome.obsolete()).isEmpty();
        assertThat(outcome.kept()).containsExactlyInAnyOrder("overview.svg", "overview.plantuml.svg",
            "aggregate-B.svg", "aggregate-B.plantuml.svg");
        assertThat(outcome.shown(output)).containsExactly("overview.svg");
    }

    @Test
    @DisplayName("renders models once, takes them from the cache the next time and puts the links in afterwards")
    void shouldRenderModelsWithCache() {
        final Map<String, String> kept = new TreeMap<>();
        final ImageCachePort cache = new ImageCachePort() {
            @Override
            public Optional<String> read(final String key) {
                return Optional.ofNullable(kept.get(key));
            }

            @Override
            public void write(final String key, final String svg) {
                kept.put(key, svg);
            }
        };
        final ImageRenderingService service = new ImageRenderingService((coordinates, settings) -> {
            provided.add(coordinates.name());
            return renderer(coordinates);
        }, "1.0", cache);
        final ModelImage model = new ModelImage("process-order", "processes/order.bpmn.svg", "Order", "<bpmn/>",
            Map.of("Task_check", "../architecture.html#process-order-task-check"));

        final ImageRenderingService.ImageOutcome first = service.renderModels(List.of(model), List.of("svg"),
            settings(ImageSource.PLANTUML));
        final ImageRenderingService.ImageOutcome second = service.renderModels(List.of(model), List.of("svg"),
            settings(ImageSource.PLANTUML));
        final ImageRenderingService.ImageOutcome again = ImageRenderingService.withoutCache(() ->
            service.renderModels(List.of(model), List.of("svg"), settings(ImageSource.PLANTUML)));
        final ImageRenderingService.ImageOutcome none = service.renderModels(List.of(model), List.of("html"),
            settings(ImageSource.PLANTUML));

        assertThat(first.images()).extracting(Document::fileName).containsExactly("processes/order.bpmn.svg");
        assertThat(second.images()).isEqualTo(first.images());
        assertThat(again.images()).isEqualTo(first.images());
        assertThat(provided).containsExactly("bpmn");
        assertThat(rendered).containsExactly("bpmn:<bpmn/>", "bpmn:<bpmn/>");
        assertThat(kept).hasSize(1).allSatisfy((key, svg) -> assertThat(key).hasSize(64));
        assertThat(none.images()).isEmpty();
        assertThat(none.obsolete()).containsExactly("processes/order.bpmn.svg");
        final ModelImage moved = new ModelImage("process-order", "processes/order.bpmn.svg", "Order", "<bpmn/>",
            Map.of("Task_check", "../pages/architecture.html#process-order-task-check"));
        assertThat(service.renderModels(List.of(moved), List.of("svg"), settings(ImageSource.PLANTUML)).images())
            .singleElement().extracting(Document::content).asString()
            .contains("<a href=\"../pages/architecture.html#process-order-task-check\">");
        assertThat(first.images().getFirst().content()).contains("<a href=\"../architecture.html#process-order-task-check\">");
        assertThat(rendered).hasSize(2);
    }

    @Test
    @DisplayName("wraps the elements with a target in links and leaves the others alone")
    void shouldWrapElementsInLinks() {
        final String svg = "<svg><g class=\"djs-group\"><g class=\"djs-element djs-shape\" data-element-id=\"A\">"
            + "<g class=\"djs-visual\"><rect/></g></g></g><g class=\"djs-element djs-shape\" data-element-id=\"B\">"
            + "<g/></g></svg>";

        assertThat(ImageLinks.wrap(svg, Map.of("A", "page.html#a&b"))).isEqualTo("<svg><g class=\"djs-group\">"
            + "<a href=\"page.html#a&amp;b\"><g class=\"djs-element djs-shape\" data-element-id=\"A\">"
            + "<g class=\"djs-visual\"><rect/></g></g></a></g><g class=\"djs-element djs-shape\" "
            + "data-element-id=\"B\"><g/></g></svg>");
        assertThat(ImageLinks.wrap(svg, Map.of())).isSameAs(svg);
    }

    private ImageRenderingService service(final Set<String> unavailable) {
        final RendererProvisionPort provision = (coordinates, settings) -> {
            provided.add(coordinates + " " + coordinates.managedVersions());
            if (unavailable.contains(coordinates.name())) {
                throw new DddlensException(DddlensException.RENDERER_UNAVAILABLE, "not resolvable");
            }
            return renderer(coordinates);
        };
        return new ImageRenderingService(provision, "1.0");
    }

    private ImageRenderPort renderer(final RendererCoordinates coordinates) {
        return new ImageRenderPort() {
            @Override
            public String name() {
                return coordinates.name();
            }

            @Override
            public ImageSource source() {
                return ImageSource.ofFileName(coordinates.name());
            }

            @Override
            public List<RenderedImage> render(final List<ImageRequest> requests, final ImageSettings settings) {
                return requests.stream().map(request -> {
                    rendered.add(coordinates.name() + ":" + request.text());
                    return request.text().contains("broken") ? RenderedImage.failed(request.diagramId(),
                        "broken text") : RenderedImage.of(request.diagramId(), "bpmn".equals(coordinates.name())
                        ? "<svg><g class=\"djs-element djs-shape\" data-element-id=\"Task_check\"><rect/></g></svg>"
                        : "<svg/>");
                }).toList();
            }
        };
    }

    private static ImageSettings settings(final ImageSource... sources) {
        return new ImageSettings(Set.of(sources), null, null, new TreeMap<>(Map.of("plantuml", "1.2025.9",
            "other", "1")), Duration.ofSeconds(10), null);
    }
}
