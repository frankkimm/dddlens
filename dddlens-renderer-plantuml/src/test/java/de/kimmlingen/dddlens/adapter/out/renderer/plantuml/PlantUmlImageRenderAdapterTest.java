package de.kimmlingen.dddlens.adapter.out.renderer.plantuml;

import de.kimmlingen.dddlens.application.diagrams.model.ImageRequest;
import de.kimmlingen.dddlens.application.diagrams.model.RenderedImage;
import de.kimmlingen.dddlens.domain.diagram.ImageBackground;
import de.kimmlingen.dddlens.domain.diagram.ImageIsolation;
import de.kimmlingen.dddlens.domain.diagram.ImageLayout;
import de.kimmlingen.dddlens.domain.diagram.ImageSettings;
import de.kimmlingen.dddlens.domain.diagram.ImageSource;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("PlantUmlImageRenderAdapter")
class PlantUmlImageRenderAdapterTest {

    private static final String CLASSES = """
        @startuml
        title Order
        class Order <<AggregateRoot>>
        class OrderLine <<Entity>>
        Order *-- OrderLine : lines
        @enduml
        """;

    private final PlantUmlImageRenderAdapter adapter = new PlantUmlImageRenderAdapter();

    @Test
    @DisplayName("renders an SVG with Graphviz as WebAssembly, the same twice, without source and version")
    void shouldRenderWithGraphviz() {
        final List<RenderedImage> first = adapter.render(List.of(new ImageRequest("order", CLASSES)),
            settings(ImageLayout.GRAPHVIZ, ImageBackground.WHITE));
        final List<RenderedImage> second = adapter.render(List.of(new ImageRequest("order", CLASSES)),
            settings(ImageLayout.GRAPHVIZ, ImageBackground.WHITE));

        assertThat(first).singleElement().satisfies(image -> {
            assertThat(image.rendered()).as(image.error()).isTrue();
            assertThat(image.svg()).contains("<svg", "OrderLine", "#FFFFFF").doesNotContain("plantuml-src", "\r");
        });
        assertThat(second.getFirst().svg()).isEqualTo(first.getFirst().svg());
        assertThat(adapter.name()).isEqualTo("plantuml");
        assertThat(adapter.source()).isEqualTo(ImageSource.PLANTUML);
    }

    @Test
    @DisplayName("renders with Smetana and a transparent background")
    void shouldRenderWithSmetanaAndTransparentBackground() {
        final RenderedImage image = adapter.render(List.of(new ImageRequest("order", CLASSES)),
            settings(ImageLayout.SMETANA, ImageBackground.TRANSPARENT)).getFirst();

        assertThat(image.rendered()).as(image.error()).isTrue();
        assertThat(image.svg()).contains("OrderLine").doesNotContain("#FFFFFF\"");
    }

    @Test
    @DisplayName("reports a text PlantUML cannot read for this diagram only")
    void shouldReportABrokenText() {
        final List<RenderedImage> images = adapter.render(List.of(new ImageRequest("broken", "@startuml\nclass {{\n"
            + "@enduml\n"), new ImageRequest("order", CLASSES)), settings(ImageLayout.SMETANA, ImageBackground.WHITE));

        assertThat(images.get(0).rendered()).isFalse();
        assertThat(images.get(0).error()).contains("PlantUML cannot read the text");
        assertThat(images.get(1).rendered()).isTrue();
    }

    @Test
    @DisplayName("inserts background and layout after the start of the diagram only")
    void shouldPrepareTheTextForRendering() {
        assertThat(PlantUmlImageRenderAdapter.prepare(CLASSES, settings(ImageLayout.SMETANA,
            ImageBackground.TRANSPARENT))).startsWith("@startuml\nskinparam defaultFontName \"Liberation Sans\"\n"
                + "skinparam circledCharacterFontName \"Liberation Sans\"\nskinparam backgroundColor transparent\n"
                + "!pragma layout smetana\ntitle Order\n");
        assertThat(PlantUmlImageRenderAdapter.prepare("no start", settings(ImageLayout.GRAPHVIZ,
            ImageBackground.WHITE))).isEqualTo("no start");
    }

    @Test
    @DisplayName("lays out a large diagram with the installed Graphviz and a small one with WebAssembly")
    void shouldTakeTheInstalledGraphvizForLargeDiagrams() {
        final java.util.Optional<java.nio.file.Path> dot = java.util.Optional.of(java.nio.file.Path.of("dot"));
        final String large = "@startuml\n" + "class A\n".repeat(LocalGraphviz.LARGE_TEXT / 8) + "@enduml\n";

        assertThat(PlantUmlImageRenderAdapter.engine(CLASSES, dot)).isEqualTo(PlantUmlImageRenderAdapter.VIZJS);
        assertThat(PlantUmlImageRenderAdapter.engine(large, dot)).isEqualTo("dot");
        assertThat(PlantUmlImageRenderAdapter.engine(large, java.util.Optional.empty()))
            .isEqualTo(PlantUmlImageRenderAdapter.VIZJS);
    }

    @Test
    @DisplayName("finds dot on the path or at the usual places, a set one first")
    void shouldFindTheGraphvizProgram(@org.junit.jupiter.api.io.TempDir final java.nio.file.Path folder)
            throws java.io.IOException {
        final boolean windows = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT)
            .startsWith("windows");
        final java.nio.file.Path dot = java.nio.file.Files.createFile(folder.resolve(windows ? "dot.exe" : "dot"));
        // only an executable file counts as the program; on Windows every file is executable
        assertThat(dot.toFile().setExecutable(true)).isTrue();

        assertThat(LocalGraphviz.find(java.util.Map.of("PATH", folder.toString()), windows ? "Windows 11" : "Linux"))
            .contains(dot);
        // without it on the path only the usual places of an installer count
        LocalGraphviz.find(java.util.Map.of("PATH", folder.resolve("missing").toString()), "Windows 11")
            .ifPresent(found -> assertThat(found.toString()).contains("Graphviz"));

        System.setProperty(LocalGraphviz.PROPERTY, dot.toString());
        try {
            assertThat(LocalGraphviz.dot()).contains(dot);
        } finally {
            System.clearProperty(LocalGraphviz.PROPERTY);
        }
    }

    @Test
    @DisplayName("removes source, version and carriage returns from an SVG")
    void shouldNormalizeTheSvg() {
        assertThat(SvgNormalizer.normalize("<svg>\r\n<?plantuml-src abc?><?plantuml 1.2025.10?>"
            + "<!--SRC=[abc]\n-->x</svg>")).isEqualTo("<svg>\nx</svg>");
    }

    private static ImageSettings settings(final ImageLayout layout, final ImageBackground background) {
        return new ImageSettings(Set.of(ImageSource.PLANTUML), layout, background, new TreeMap<>(),
            Duration.ofSeconds(60), ImageIsolation.IN_PROCESS);
    }
}
