package de.kimmlingen.dddlens.domain.diagram;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DisplayProfileTest {

    @Test
    void shouldKeepTheBehaviourOfEarlierVersionsByDefault() {
        final DisplayProfile defaults = DisplayProfile.DEFAULTS;

        assertThat(defaults.legend()).isTrue();
        assertThat(defaults.legendLayout()).isEqualTo(LegendLayout.HORIZONTAL);
        assertThat(defaults.fields()).isTrue();
        assertThat(defaults.methods()).isTrue();
        assertThat(defaults.layout()).isEqualTo(DisplayProfile.TOP_DOWN);
        assertThat(defaults.aggregatesLeft()).isFalse();
    }

    @Test
    void shouldAcceptLayoutsIgnoringCase() {
        assertThat(DisplayProfile.layoutOf("aggregates_left")).isEqualTo(DisplayProfile.AGGREGATES_LEFT);
        assertThatThrownBy(() -> DisplayProfile.layoutOf("LEFT_RIGHT"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("unknown value 'LEFT_RIGHT'; expected one of TOP_DOWN, AGGREGATES_LEFT");
        assertThatThrownBy(() -> DisplayProfile.layoutOf(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldReadTheValuesOfOriginVersionsAndLegendLayout() {
        assertThat(OriginDisplay.ofFileName("Both")).isEqualTo(OriginDisplay.BOTH);
        assertThat(OriginDisplay.fileNames()).containsExactly("none", "layer", "module", "both", "context", "all");
        assertThat(OriginDisplay.LAYER.fileName()).isEqualTo("layer");
        assertThat(VersionDisplay.ofFileName("dddlens")).isEqualTo(VersionDisplay.DDDLENS);
        assertThat(VersionDisplay.fileNames()).containsExactly("none", "project", "dddlens", "both");
        assertThat(VersionDisplay.PROJECT.fileName()).isEqualTo("project");
        assertThat(LegendLayout.ofFileName("vertical")).isEqualTo(LegendLayout.VERTICAL);
        assertThat(LegendLayout.fileNames()).containsExactly("horizontal", "vertical");
        assertThat(LegendLayout.HORIZONTAL.fileName()).isEqualTo("horizontal");
        assertThatThrownBy(() -> OriginDisplay.ofFileName("package"))
            .hasMessage("unknown value 'package'; expected one of none, layer, module, both, context, all");
        assertThatThrownBy(() -> VersionDisplay.ofFileName(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldTellWhichPartsAreShown() {
        assertThat(List.of(OriginDisplay.values())).filteredOn(OriginDisplay::showsLayer)
            .containsExactly(OriginDisplay.LAYER, OriginDisplay.BOTH, OriginDisplay.ALL);
        assertThat(List.of(OriginDisplay.values())).filteredOn(OriginDisplay::showsModule)
            .containsExactly(OriginDisplay.MODULE, OriginDisplay.BOTH, OriginDisplay.ALL);
        assertThat(List.of(OriginDisplay.values())).filteredOn(OriginDisplay::showsPart)
            .containsExactly(OriginDisplay.CONTEXT, OriginDisplay.ALL);
        assertThat(List.of(VersionDisplay.values())).filteredOn(VersionDisplay::showsProject)
            .containsExactly(VersionDisplay.PROJECT, VersionDisplay.BOTH);
        assertThat(List.of(VersionDisplay.values())).filteredOn(VersionDisplay::showsDddlens)
            .containsExactly(VersionDisplay.DDDLENS, VersionDisplay.BOTH);
    }

    @Test
    void shouldAttachTheProfileToASpecificationWithoutChangingItsEquality() {
        final DiagramSpec spec = new DiagramSpec("overview", DiagramKind.DOMAIN_OVERVIEW, "Overview", List.of());
        final DisplayProfile profile = new DisplayProfile(false, LegendLayout.VERTICAL, false, true,
            DisplayProfile.AGGREGATES_LEFT, OriginDisplay.LAYER, VersionDisplay.BOTH);

        final DiagramSpec withDisplay = spec.withDisplay(profile);

        assertThat(spec.display()).isEqualTo(DisplayProfile.DEFAULTS);
        assertThat(withDisplay.display()).isEqualTo(profile);
        assertThat(withDisplay).isEqualTo(spec).hasSameHashCodeAs(spec);
        assertThat(withDisplay).isNotEqualTo(new DiagramSpec("other", DiagramKind.DOMAIN_OVERVIEW, "Overview",
            List.of()));
        assertThat(withDisplay.family()).isEqualTo(DiagramFamily.DOMAIN);
    }
}
