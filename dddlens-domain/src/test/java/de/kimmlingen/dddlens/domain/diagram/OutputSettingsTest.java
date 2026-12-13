package de.kimmlingen.dddlens.domain.diagram;

import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OutputSettingsTest {

    @Test
    void shouldApplyTheDefaultsOfTheImages() {
        final ImageSettings settings = ImageSettings.defaults();

        assertThat(settings.sources()).containsExactly(ImageSource.PLANTUML, ImageSource.NOMNOML);
        assertThat(settings.layout()).isEqualTo(ImageLayout.GRAPHVIZ);
        assertThat(settings.background()).isEqualTo(ImageBackground.WHITE);
        assertThat(settings.versions()).isEmpty();
        assertThat(settings.timeout()).isEqualTo(Duration.ofSeconds(60));
        assertThat(settings.isolation()).isEqualTo(ImageIsolation.PROCESS);
        assertThat(settings.renders(ImageSource.PLANTUML)).isTrue();
        assertThat(settings.renders(ImageSource.NOMNOML)).isTrue();
        assertThat(new ImageSettings(Set.of(), null, null, null, null, null).sources())
            .containsExactly(ImageSource.PLANTUML, ImageSource.NOMNOML);
        assertThat(OutputFormats.DEFAULT).containsExactly("nomnoml", "plantuml", "html", "svg");
    }

    @Test
    void shouldKeepTheChosenSettingsOfTheImages() {
        final ImageSettings settings = new ImageSettings(Set.of(ImageSource.NOMNOML, ImageSource.PLANTUML),
            ImageLayout.SMETANA, ImageBackground.TRANSPARENT, new TreeMap<>(Map.of("plantuml", "1.2025.10")),
            Duration.ofSeconds(5), ImageIsolation.IN_PROCESS);

        assertThat(settings.sources()).containsExactly(ImageSource.PLANTUML, ImageSource.NOMNOML);
        assertThat(settings.version("plantuml")).isEqualTo("1.2025.10");
        assertThat(settings.version("nomnoml")).isNull();
        assertThat(settings.isolation()).isEqualTo(ImageIsolation.IN_PROCESS);
        assertThatThrownBy(() -> settings.versions().put("x", "y")).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void shouldRejectATimeoutThatIsNotPositive() {
        assertThatThrownBy(() -> new ImageSettings(null, null, null, null, Duration.ZERO, null))
            .hasMessage("timeout must be positive: PT0S");
    }

    @Test
    void shouldReadTheValuesByTheirNameInTheConfiguration() {
        assertThat(ImageLayout.fileNames()).containsExactly("graphviz", "smetana", "graphviz-local");
        assertThat(ImageLayout.ofFileName("Graphviz_Local")).isEqualTo(ImageLayout.GRAPHVIZ_LOCAL);
        assertThat(ImageSource.ofFileName("nomnoml")).isEqualTo(ImageSource.NOMNOML);
        assertThat(ImageBackground.fileNames()).containsExactly("white", "transparent");
        assertThat(ImageIsolation.ofFileName("in-process")).isEqualTo(ImageIsolation.IN_PROCESS);
        assertThat(ImageIsolation.PROCESS.fileName()).isEqualTo("process");
        assertThatThrownBy(() -> ImageSource.ofFileName("mermaid"))
            .hasMessage("unknown value 'mermaid'; expected one of plantuml, nomnoml");
        assertThatThrownBy(() -> ImageBackground.ofFileName(null))
            .hasMessage("unknown value 'null'; expected one of white, transparent");
    }

    @Test
    void shouldNameTheImageFilesLikeTheRenderScripts() {
        assertThat(ImageSource.PLANTUML.imageSuffix()).isEqualTo(".plantuml.svg");
        assertThat(ImageSource.NOMNOML.imageSuffix()).isEqualTo(".svg");
    }

    @Test
    void shouldApplyTheDefaultsOfThePage() {
        assertThat(PageSettings.defaults()).isEqualTo(new PageSettings(true, ImageSource.PLANTUML, "diagrams.md"));
        assertThat(PageSettings.disabled().enabled()).isFalse();
        assertThat(new PageSettings(true, ImageSource.NOMNOML, " ").name()).isEqualTo("diagrams.md");
        assertThat(PageSettings.defaults().withName("diagramme.md").name()).isEqualTo("diagramme.md");
        assertThatThrownBy(() -> new PageSettings(true, null, "docs/diagrams.md"))
            .hasMessage("page name must be a file name: docs/diagrams.md");
    }
}
