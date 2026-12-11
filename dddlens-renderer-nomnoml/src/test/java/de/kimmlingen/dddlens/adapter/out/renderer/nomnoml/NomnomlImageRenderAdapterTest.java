package de.kimmlingen.dddlens.adapter.out.renderer.nomnoml;

import de.kimmlingen.dddlens.application.diagrams.model.ImageRequest;
import de.kimmlingen.dddlens.application.diagrams.model.RenderedImage;
import de.kimmlingen.dddlens.domain.diagram.ImageSettings;
import de.kimmlingen.dddlens.domain.diagram.ImageSource;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("NomnomlImageRenderAdapter")
class NomnomlImageRenderAdapterTest {

    private static final String TEXT = "#background: #ffffff\n[<frame> Order | [OrderLine]]\n[Order] -> [Customer]\n";

    private final NomnomlImageRenderAdapter adapter = new NomnomlImageRenderAdapter();

    @Test
    @DisplayName("renders an SVG without browser, the same twice, with the background of the text")
    void shouldRenderTheSameSvgTwice() {
        final List<RenderedImage> first = adapter.render(List.of(new ImageRequest("order", TEXT)),
            ImageSettings.defaults());
        final List<RenderedImage> second = adapter.render(List.of(new ImageRequest("order", TEXT)),
            ImageSettings.defaults());

        assertThat(first).singleElement().satisfies(image -> {
            assertThat(image.rendered()).as(image.error()).isTrue();
            assertThat(image.svg()).contains("<svg", "OrderLine", "#ffffff");
        });
        assertThat(second.getFirst().svg()).isEqualTo(first.getFirst().svg());
        assertThat(adapter.name()).isEqualTo("nomnoml");
        assertThat(adapter.source()).isEqualTo(ImageSource.NOMNOML);
    }

    @Test
    @DisplayName("reports a text nomnoml cannot read for this diagram only")
    void shouldReportABrokenText() {
        final List<RenderedImage> images = adapter.render(List.of(new ImageRequest("broken", "[A] -> [\n"),
            new ImageRequest("order", TEXT)), ImageSettings.defaults());

        assertThat(images.get(0).rendered()).isFalse();
        assertThat(images.get(0).error()).contains("nomnoml cannot read the text");
        assertThat(images.get(1).rendered()).isTrue();
    }

    @Test
    @DisplayName("rejects another version of nomnoml than the one it contains")
    void shouldRejectAnotherVersion() {
        final ImageSettings other = new ImageSettings(Set.of(ImageSource.NOMNOML), null, null,
            new TreeMap<>(Map.of("nomnoml", "1.6.0")), Duration.ofSeconds(60), null);

        assertThatThrownBy(() -> adapter.render(List.of(new ImageRequest("order", TEXT)), other))
            .hasMessageContaining("contains nomnoml 1.7.0, not 1.6.0");
    }
}
