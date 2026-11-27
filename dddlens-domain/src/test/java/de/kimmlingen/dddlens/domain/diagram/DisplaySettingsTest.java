package de.kimmlingen.dddlens.domain.diagram;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DisplaySettingsTest {

    private static final DiagramSpec OVERVIEW = spec("overview", DiagramKind.DOMAIN_OVERVIEW);

    private static final DiagramSpec ORDER = spec("aggregate-Order", DiagramKind.DOMAIN_AGGREGATE);

    private static final DiagramSpec ADAPTER = spec("adapter-in-overview", DiagramKind.ADAPTER_IN_OVERVIEW);

    private static final DiagramSpec SEQUENCE = spec("sequence-PlaceOrder", DiagramKind.SEQUENCE);

    private static final List<DiagramSpec> ALL = List.of(OVERVIEW, ORDER, ADAPTER, SEQUENCE);

    @Test
    void shouldUseTheDefaultsWithoutSettings() {
        assertThat(ALL).filteredOn(spec -> spec != OVERVIEW).allSatisfy(spec ->
            assertThat(DisplaySettings.NONE.profileFor(spec)).isEqualTo(DisplayProfile.DEFAULTS));
        // The overview shows only the class names unless fields or methods are switched on.
        assertThat(DisplaySettings.NONE.profileFor(OVERVIEW)).isEqualTo(DisplayProfile.OVERVIEW_DEFAULTS);
        assertThat(DisplayProfile.OVERVIEW_DEFAULTS.fields()).isFalse();
        assertThat(DisplayProfile.OVERVIEW_DEFAULTS.methods()).isFalse();
        assertThat(new DisplaySettings(new DisplayValues(null, null, true, true, null, null, null), null, null)
            .profileFor(OVERVIEW).fields()).isTrue();
        assertThat(DisplaySettings.NONE.violations(ALL)).isEmpty();
        assertThat(DisplaySettings.NONE.unknownDiagrams(ALL)).isEmpty();
    }

    @Test
    void shouldLetTheMostSpecificLevelWin() {
        final DisplaySettings settings = new DisplaySettings(
            legend(false).overlay(values(null, null, OriginDisplay.MODULE)),
            Map.of(DiagramFamily.DOMAIN, new DisplayValues(true, null, false, null, null, null, null)),
            diagrams(Map.of("aggregate-Order", new DisplayValues(false, LegendLayout.VERTICAL, null, null,
                "aggregates_left", OriginDisplay.LAYER, VersionDisplay.PROJECT))));

        final DisplayProfile overview = settings.profileFor(OVERVIEW);
        final DisplayProfile order = settings.profileFor(ORDER);
        final DisplayProfile adapter = settings.profileFor(ADAPTER);
        final DisplayProfile sequence = settings.profileFor(SEQUENCE);

        assertThat(overview.legend()).isTrue();
        assertThat(overview.fields()).isFalse();
        assertThat(overview.methods()).isFalse();
        assertThat(order.methods()).isTrue();
        assertThat(overview.layout()).isEqualTo(DisplayProfile.TOP_DOWN);
        assertThat(overview.origin()).isEqualTo(OriginDisplay.MODULE);
        assertThat(order.legend()).isFalse();
        assertThat(order.legendLayout()).isEqualTo(LegendLayout.VERTICAL);
        assertThat(order.fields()).isFalse();
        assertThat(order.layout()).isEqualTo(DisplayProfile.AGGREGATES_LEFT);
        assertThat(order.origin()).isEqualTo(OriginDisplay.LAYER);
        assertThat(order.versions()).isEqualTo(VersionDisplay.PROJECT);
        assertThat(adapter.legend()).isFalse();
        assertThat(adapter.fields()).isTrue();
        assertThat(sequence.legend()).isFalse();
        assertThat(sequence.origin()).isEqualTo(OriginDisplay.MODULE);
    }

    @Test
    void shouldAllowOptionsOfOtherFamiliesForAllDiagrams() {
        final DisplaySettings settings = new DisplaySettings(
            new DisplayValues(null, null, false, false, "AGGREGATES_LEFT", null, null), null, null);

        assertThat(settings.violations(ALL)).isEmpty();
        assertThat(settings.profileFor(ORDER).aggregatesLeft()).isTrue();
    }

    @Test
    void shouldReportOptionsSetForAFamilyOrDiagramTheyDoNotApplyTo() {
        final DisplaySettings settings = new DisplaySettings(null,
            Map.of(DiagramFamily.ADAPTERS, new DisplayValues(null, null, null, null, "TOP_DOWN", null, null),
                DiagramFamily.SEQUENCES, new DisplayValues(null, null, false, null, null, null, null)),
            diagrams(Map.of("sequence-PlaceOrder", new DisplayValues(null, null, null, true, null, null, null),
                "aggregate-Order", new DisplayValues(null, null, false, false, "TOP_DOWN", null, null),
                "aggregate-Missing", new DisplayValues(null, null, null, true, "TOP_DOWN", null, null))));

        assertThat(settings.violations(ALL)).containsExactlyInAnyOrder(
            "display.adapters.layout: the option layout does not apply to adapters diagrams; it applies to domain.",
            "display.sequences.fields: the option fields does not apply to sequences diagrams; it applies to domain,"
                + " adapters.",
            "display.diagrams.sequence-PlaceOrder.methods: the option methods does not apply to sequences diagrams;"
                + " it applies to domain, adapters.");
    }

    @Test
    void shouldNameDiagramSettingsWithoutDiagram() {
        final DisplaySettings settings = new DisplaySettings(null, null,
            diagrams(Map.of("aggregate-Order", legend(false), "topic-Old", legend(false),
                "aggregate-Missing", legend(true))));

        assertThat(settings.unknownDiagrams(ALL)).containsExactly("aggregate-Missing", "topic-Old");
    }

    @Test
    void shouldTakeTheLayoutOfTheOutputSectionAsDefault() {
        final DisplaySettings settings = DisplaySettings.NONE.withDefaultLayout("AGGREGATES_LEFT");
        final DisplaySettings explicit = new DisplaySettings(new DisplayValues(null, null, null, null, "TOP_DOWN",
            null, null), null, null).withDefaultLayout("AGGREGATES_LEFT");

        assertThat(settings.profileFor(ORDER).layout()).isEqualTo(DisplayProfile.AGGREGATES_LEFT);
        assertThat(explicit.profileFor(ORDER).layout()).isEqualTo(DisplayProfile.TOP_DOWN);
    }

    @Test
    void shouldCombineAndDescribeTheValuesOfALevel() {
        final DisplayValues values = new DisplayValues(true, LegendLayout.HORIZONTAL, true, false, "top_down",
            OriginDisplay.BOTH, VersionDisplay.NONE);

        assertThat(DisplayValues.EMPTY.isEmpty()).isTrue();
        assertThat(values.isEmpty()).isFalse();
        assertThat(values.layout()).isEqualTo("TOP_DOWN");
        assertThat(values.options()).containsExactly(DisplayOption.values());
        assertThat(values.overlay(null)).isSameAs(values);
        assertThat(DisplayValues.EMPTY.overlay(values)).isEqualTo(values);
        assertThat(values.overlay(DisplayValues.EMPTY)).isEqualTo(values);
    }

    private static DisplayValues legend(final boolean legend) {
        return new DisplayValues(legend, null, null, null, null, null, null);
    }

    private static DisplayValues values(final String layout, final VersionDisplay versions,
            final OriginDisplay origin) {
        return new DisplayValues(null, null, null, null, layout, origin, versions);
    }

    private static TreeMap<String, DisplayValues> diagrams(final Map<String, DisplayValues> diagrams) {
        return new TreeMap<>(diagrams);
    }

    private static DiagramSpec spec(final String id, final DiagramKind kind) {
        return new DiagramSpec(id, kind, id, List.of());
    }
}
