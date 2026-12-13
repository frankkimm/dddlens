package de.kimmlingen.dddlens.adapter.out.renderer.bpmn;

import de.kimmlingen.dddlens.application.diagrams.model.ImageRequest;
import de.kimmlingen.dddlens.application.diagrams.model.RenderedImage;
import de.kimmlingen.dddlens.domain.diagram.ImageSettings;
import de.kimmlingen.dddlens.domain.diagram.ImageSource;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("BpmnImageRenderAdapter")
class BpmnImageRenderAdapterTest {

    private static final Path GOLDEN = Path.of("src/test/resources/de/kimmlingen/dddlens/adapter/out/renderer/bpmn"
        + "/shipping.bpmn.svg");

    private final BpmnImageRenderAdapter adapter = new BpmnImageRenderAdapter();

    @Test
    @DisplayName("renders the drawing of the model the same twice, every element with its id, with the bpmn.io logo")
    void shouldRenderTheSameSvgTwice() throws IOException {
        final String model = resource("shipping.bpmn");

        final List<RenderedImage> first = adapter.render(List.of(new ImageRequest("shipping", model)),
            ImageSettings.defaults());
        final List<RenderedImage> second = adapter.render(List.of(new ImageRequest("shipping", model)),
            ImageSettings.defaults());

        assertThat(first).singleElement().satisfies(image -> assertThat(image.rendered()).as(image.error()).isTrue());
        final String svg = first.getFirst().svg();
        assertThat(second.getFirst().svg()).isEqualTo(svg);
        assertThat(svg).contains("<svg", "href=\"https://bpmn.io\"", "Powered by bpmn.io");
        final Matcher ids = Pattern.compile("BPMN(?:Shape|Edge) [^>]*bpmnElement=\"([^\"]+)\"").matcher(model);
        while (ids.find()) {
            assertThat(svg).contains("data-element-id=\"" + ids.group(1) + "\"");
        }
        if (Boolean.getBoolean("dddlens.updateGolden")) {
            Files.writeString(GOLDEN, svg, StandardCharsets.UTF_8);
        }
        assertThat(svg).isEqualTo(Files.readString(GOLDEN, StandardCharsets.UTF_8));
        assertThat(adapter.name()).isEqualTo("bpmn");
        assertThat(adapter.source()).isEqualTo(ImageSource.BPMN);
    }

    @Test
    @DisplayName("renders several models at the same time in the order of the requests and reports a broken one")
    void shouldRenderSeveralAndReportABrokenModel() throws IOException {
        final String model = resource("shipping.bpmn");

        final List<RenderedImage> images = adapter.render(List.of(new ImageRequest("a", model),
            new ImageRequest("broken", "<definitions"), new ImageRequest("b", model)), ImageSettings.defaults());

        assertThat(images).extracting(RenderedImage::diagramId).containsExactly("a", "broken", "b");
        assertThat(images.get(0).rendered()).isTrue();
        assertThat(images.get(1).rendered()).isFalse();
        assertThat(images.get(1).error()).contains("bpmn-js");
        assertThat(images.get(2).svg()).isEqualTo(images.get(0).svg());
    }

    @Test
    @DisplayName("extends the image below the drawing for the logo and leaves an unreadable image alone")
    void shouldPutTheLogoBelowTheDrawing() {
        final String svg = BpmnImageRenderAdapter.withLogo("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"100\" "
            + "height=\"50\" viewBox=\"10 20 100 50\" version=\"1.1\"><g/></svg>");

        assertThat(svg).contains("height=\"75\"", "viewBox=\"10 20 100 75\"", "<svg x=\"57\" y=\"72\"")
            .endsWith("</a></svg>");
        assertThat(BpmnImageRenderAdapter.withLogo("<svg/>")).isEqualTo("<svg/>");
    }

    @Test
    @DisplayName("rejects another version of bpmn-js than the one it contains")
    void shouldRejectAnotherVersion() {
        final ImageSettings other = new ImageSettings(Set.of(ImageSource.BPMN), null, null,
            new TreeMap<>(Map.of("bpmn-js", "17.0.0")), Duration.ofSeconds(60), null);

        assertThatThrownBy(() -> adapter.render(List.of(new ImageRequest("x", "<definitions/>")), other))
            .hasMessageContaining("contains bpmn-js 18.33.1, not 17.0.0");
    }

    private static String resource(final String name) throws IOException {
        try (InputStream in = BpmnImageRenderAdapterTest.class.getResourceAsStream(name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
