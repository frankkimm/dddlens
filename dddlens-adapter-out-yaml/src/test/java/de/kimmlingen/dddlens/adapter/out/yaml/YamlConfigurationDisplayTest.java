package de.kimmlingen.dddlens.adapter.out.yaml;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.diagram.DiagramFamily;
import de.kimmlingen.dddlens.domain.diagram.DisplayProfile;
import de.kimmlingen.dddlens.domain.diagram.DisplaySettings;
import de.kimmlingen.dddlens.domain.diagram.LegendLayout;
import de.kimmlingen.dddlens.domain.diagram.OriginDisplay;
import de.kimmlingen.dddlens.domain.diagram.VersionDisplay;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("YamlConfigurationAdapter: display options, layers and modules")
class YamlConfigurationDisplayTest {

    private static final String HEADER = """
        version: 1
        basePackage: com.example.shop
        scope:
          packages: [domain..]
        """;

    private final YamlConfigurationAdapter adapter = new YamlConfigurationAdapter();

    @TempDir
    private Path dir;

    @Test
    @DisplayName("reads the options on all three levels")
    void shouldReadTheOptionsOnAllLevels() throws IOException {
        final DddlensConfiguration configuration = adapter.load(write(HEADER + """
            display:
              legend: false
              legendLayout: vertical
              origin: layer
              versions: dddlens
              domain: { legend: true, fields: false, methods: false, layout: aggregates_left }
              adapters: { fields: false, origin: module }
              sequences: { versions: none }
              diagrams:
                aggregate-Order: { legend: false, layout: TOP_DOWN, origin: both, versions: project }
            """));

        final DisplaySettings display = configuration.display();
        assertThat(display.all().legend()).isFalse();
        assertThat(display.all().legendLayout()).isEqualTo(LegendLayout.VERTICAL);
        assertThat(display.all().origin()).isEqualTo(OriginDisplay.LAYER);
        assertThat(display.all().versions()).isEqualTo(VersionDisplay.DDDLENS);
        assertThat(display.families().get(DiagramFamily.DOMAIN).layout()).isEqualTo(DisplayProfile.AGGREGATES_LEFT);
        assertThat(display.families().get(DiagramFamily.DOMAIN).methods()).isFalse();
        assertThat(display.families().get(DiagramFamily.ADAPTERS).origin()).isEqualTo(OriginDisplay.MODULE);
        assertThat(display.families().get(DiagramFamily.SEQUENCES).versions()).isEqualTo(VersionDisplay.NONE);
        assertThat(display.diagrams().get("aggregate-Order").origin()).isEqualTo(OriginDisplay.BOTH);
        assertThat(display.diagrams().get("aggregate-Order").versions()).isEqualTo(VersionDisplay.PROJECT);
    }

    @Test
    @DisplayName("accepts a configuration without display options")
    void shouldAcceptAConfigurationWithoutDisplay() throws IOException {
        final DddlensConfiguration configuration = adapter.load(write(HEADER));

        assertThat(configuration.display()).isEqualTo(DisplaySettings.NONE);
        assertThat(configuration.layers()).isEmpty();
        assertThat(configuration.modules()).isEmpty();
    }

    @Test
    @DisplayName("takes the layout of the output section as default")
    void shouldTakeTheOutputLayoutAsDefault() throws IOException {
        final DddlensConfiguration configuration = adapter.load(write(HEADER + """
            output: { layout: AGGREGATES_LEFT }
            display: { layout: aggregates_left }
            """));

        assertThat(configuration.toDisplaySettings().all().layout()).isEqualTo(DisplayProfile.AGGREGATES_LEFT);
    }

    @Test
    @DisplayName("rejects an unknown option with line and column")
    void shouldRejectUnknownOptions() throws IOException {
        final Path file = write(HEADER + """
            display:
              colors: false
            """);

        assertThatThrownBy(() -> adapter.load(file))
            .isInstanceOf(DddlensException.class)
            .hasMessageContaining("DDDLENS-001")
            .hasMessageContaining("at line 7, column 1 (display.colors)")
            .hasMessageContaining("unknown key 'colors'");
    }

    @Test
    @DisplayName("rejects an unknown family of diagrams")
    void shouldRejectUnknownFamilies() throws IOException {
        final Path file = write(HEADER + """
            display:
              system: { legend: false }
            """);

        assertThatThrownBy(() -> adapter.load(file)).hasMessageContaining("unknown key 'system'");
    }

    @Test
    @DisplayName("rejects an unknown value and names the allowed values")
    void shouldRejectUnknownValues() throws IOException {
        final Path origin = write(HEADER + """
            display: { origin: package }
            """);
        final Path layout = write(HEADER + """
            display:
              diagrams:
                aggregate-Order: { layout: LEFT_RIGHT }
            """);
        final Path legend = write(HEADER + """
            display: { domain: { legendLayout: diagonal } }
            """);
        final Path versions = write(HEADER + """
            display: { versions: all }
            """);

        assertThatThrownBy(() -> adapter.load(origin))
            .hasMessageContaining("line 5")
            .hasMessageContaining("expected one of none, layer, module, both");
        assertThatThrownBy(() -> adapter.load(layout))
            .hasMessageContaining("line 7")
            .hasMessageContaining("expected one of TOP_DOWN, AGGREGATES_LEFT");
        assertThatThrownBy(() -> adapter.load(legend)).hasMessageContaining("expected one of horizontal, vertical");
        assertThatThrownBy(() -> adapter.load(versions))
            .hasMessageContaining("expected one of none, project, dddlens, both");
    }

    @Test
    @DisplayName("rejects an option set for a family it does not apply to")
    void shouldRejectOptionsOutsideTheirFamily() throws IOException {
        final Path file = write(HEADER + """
            display: { adapters: { layout: TOP_DOWN } }
            """);

        assertThatThrownBy(() -> adapter.load(file))
            .isInstanceOf(DddlensException.class)
            .hasMessageContaining("DDDLENS-001")
            .hasMessageContaining("display.adapters.layout: the option layout does not apply to adapters diagrams");
    }

    @Test
    @DisplayName("rejects different layouts in the output and the display section")
    void shouldRejectContradictingLayouts() throws IOException {
        final Path file = write(HEADER + """
            output: { layout: AGGREGATES_LEFT }
            display: { layout: TOP_DOWN }
            """);

        assertThatThrownBy(() -> adapter.load(file))
            .isInstanceOf(DddlensException.class)
            .hasMessageContaining("output.layout (AGGREGATES_LEFT) and display.layout (TOP_DOWN) differ");
    }

    @Test
    @DisplayName("reads layers and module abbreviations")
    void shouldReadLayersAndModules() throws IOException {
        final DddlensConfiguration configuration = adapter.load(write(HEADER + """
            layers:
              - { package: shared.., name: Shared kernel, abbreviation: sk }
            modules:
              shop-application: app
              shop-adapter-in-web: web
            """));

        assertThat(configuration.layers())
            .containsExactly(new DddlensConfiguration.LayerConfig("shared..", "Shared kernel", "sk"));
        assertThat(configuration.modules()).containsExactly(java.util.Map.entry("shop-application", "app"),
            java.util.Map.entry("shop-adapter-in-web", "web"));
    }

    @Test
    @DisplayName("rejects a layer without abbreviation")
    void shouldRejectIncompleteLayers() throws IOException {
        final Path file = write(HEADER + """
            layers:
              - { package: shared.., name: Shared kernel }
            """);

        assertThatThrownBy(() -> adapter.load(file)).hasMessageContaining("abbreviation");
    }

    private Path write(final String content) throws IOException {
        final Path file = Files.createTempFile(dir, "dddlens", ".yaml");
        Files.writeString(file, content);
        return file;
    }
}
