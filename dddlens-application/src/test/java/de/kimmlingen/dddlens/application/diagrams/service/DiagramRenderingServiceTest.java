package de.kimmlingen.dddlens.application.diagrams.service;

import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.diagrams.service.DiagramRenderingService.RenderingOutcome;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.testsupport.RenderingFixture;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.diagram.DiagramFamily;
import de.kimmlingen.dddlens.domain.diagram.DisplayProfile;
import de.kimmlingen.dddlens.domain.diagram.DisplaySettings;
import de.kimmlingen.dddlens.domain.diagram.DisplayValues;
import de.kimmlingen.dddlens.domain.diagram.OriginDisplay;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.finding.Severity;
import de.kimmlingen.dddlens.domain.role.Role;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("DiagramRenderingService")
class DiagramRenderingServiceTest {

    @Test
    @DisplayName("renders a model with aggregates: sequences on woven classes, domain and adapter diagrams from the model")
    void shouldRenderModelWithAggregates() {
        final RenderingFixture fixture = new RenderingFixture();

        final RenderingOutcome outcome = fixture.service().render(RenderingFixture.model(Role.AGGREGATE_ROOT),
            RenderingFixture.environment(true, true));

        assertThat(outcome.findings()).isEmpty();
        assertThat(outcome.diagrams()).extracting(diagram -> diagram.spec().id())
            .containsExactly("woven-sequence", "overview", "adapter-in-overview");
        assertThat(outcome.diagrams()).extracting(Diagram::plantUml).containsOnly("completed");
        assertThat(fixture.calls()).containsExactly("enhance", "wovenSequences", "own", "adapters",
            "complete:woven-sequence", "complete:overview", "complete:adapter-in-overview");
    }

    @Test
    @DisplayName("renders a model without aggregates from the model, without weaving")
    void shouldRenderModelWithoutAggregates() {
        final RenderingFixture fixture = new RenderingFixture();

        final RenderingOutcome outcome = fixture.service().render(RenderingFixture.model(Role.APPLICATION_SERVICE),
            RenderingFixture.environment(true, false));

        assertThat(outcome.diagrams()).extracting(diagram -> diagram.spec().id())
            .containsExactly("model-sequence", "overview");
        assertThat(fixture.calls()).doesNotContain("enhance", "domain", "wovenSequences", "adapters")
            .startsWith("modelSequences", "own");
    }

    @Test
    @DisplayName("renders no sequences and no adapter diagrams when they are switched off")
    void shouldRespectSwitches() {
        final RenderingFixture fixture = new RenderingFixture();

        final RenderingOutcome outcome = fixture.service().render(RenderingFixture.model(Role.AGGREGATE_ROOT),
            RenderingFixture.environment(false, false));

        assertThat(outcome.diagrams()).extracting(diagram -> diagram.spec().id()).containsExactly("overview");
        assertThat(fixture.calls()).containsExactly("own", "complete:overview");
    }

    @Test
    @DisplayName("turns a rejection by DomainLifeCycles into a warning and draws the sequences from the own model")
    void shouldReportRejection() {
        final RenderingFixture fixture = new RenderingFixture()
            .failingSequences(new IllegalStateException("outer", new IllegalArgumentException("inner")));

        final RenderingOutcome outcome = fixture.service().render(RenderingFixture.model(Role.AGGREGATE_ROOT),
            RenderingFixture.environment(true, true));

        assertThat(outcome.findings()).singleElement().satisfies(finding -> {
            assertThat(finding.category()).isEqualTo(FindingCategory.DLC_REJECTED);
            assertThat(finding.severity()).isEqualTo(Severity.WARNING);
            assertThat(finding.message())
                .contains("IllegalStateException: outer <- IllegalArgumentException: inner");
        });
        assertThat(outcome.diagrams()).extracting(diagram -> diagram.spec().id())
            .containsExactly("model-sequence", "overview", "adapter-in-overview");
    }

    @Test
    @DisplayName("attaches the display options in effect to every diagram before completing it")
    void shouldAttachTheDisplayProfiles() {
        final RenderingFixture fixture = new RenderingFixture();
        final RenderingEnvironment environment = withDisplay(new DisplaySettings(
            new DisplayValues(false, null, null, null, null, null, null),
            Map.of(DiagramFamily.ADAPTERS, new DisplayValues(true, null, false, null, null, null, null)),
            new TreeMap<>(Map.of("woven-sequence", new DisplayValues(null, null, null, null, null,
                OriginDisplay.LAYER, null)))));

        final RenderingOutcome outcome = fixture.service().render(RenderingFixture.model(Role.AGGREGATE_ROOT),
            environment);

        assertThat(outcome.findings()).isEmpty();
        assertThat(outcome.diagrams()).extracting(diagram -> diagram.spec().display())
            .extracting(DisplayProfile::legend, DisplayProfile::fields, DisplayProfile::origin)
            // The overview shows no fields by default.
            .containsExactly(tuple(false, true, OriginDisplay.LAYER), tuple(false, false, OriginDisplay.BOTH),
                tuple(true, false, OriginDisplay.BOTH));
    }

    @Test
    @DisplayName("reports display options of an unknown diagram as warning")
    void shouldReportUnknownDiagrams() {
        final RenderingFixture fixture = new RenderingFixture();
        final RenderingEnvironment environment = withDisplay(new DisplaySettings(null, null,
            new TreeMap<>(Map.of("aggregate-Missing", new DisplayValues(false, null, null, null, null, null,
                null)))));

        final RenderingOutcome outcome = fixture.service().render(RenderingFixture.model(Role.AGGREGATE_ROOT),
            environment);

        assertThat(outcome.findings()).singleElement().satisfies(finding -> {
            assertThat(finding.category()).isEqualTo(FindingCategory.UNKNOWN_DIAGRAM);
            assertThat(finding.severity()).isEqualTo(Severity.WARNING);
            assertThat(finding.message()).isEqualTo(
                "DDDLENS-112 display.diagrams.aggregate-Missing: no diagram has this identifier; the options are not"
                    + " applied.");
        });
        assertThat(outcome.diagrams()).hasSize(3);
    }

    @Test
    @DisplayName("rejects options set for a diagram they do not apply to")
    void shouldRejectOptionsOfADiagramOutsideTheirFamily() {
        final RenderingFixture fixture = new RenderingFixture();
        final RenderingEnvironment environment = withDisplay(new DisplaySettings(null, null,
            new TreeMap<>(Map.of("woven-sequence", new DisplayValues(null, null, false, null, null, null, null)))));

        assertThatThrownBy(() -> fixture.service().render(RenderingFixture.model(Role.AGGREGATE_ROOT), environment))
            .isInstanceOf(DddlensException.class)
            .hasMessageContaining("DDDLENS-001")
            .hasMessageContaining("display.diagrams.woven-sequence.fields");
    }

    @Test
    @DisplayName("takes the layout of the output options as default of the domain diagrams")
    void shouldTakeTheOutputLayoutAsDefault() {
        final RenderingFixture fixture = new RenderingFixture();
        final RenderingEnvironment environment = new RenderingEnvironment(RenderingFixture.configuration(false,
            false, new DddlensConfiguration.OutputConfig(null, null, null, "aggregates_left", null, null, null,
                null, false)), new AnalysisInput(null, null), Path.of("out", "enhanced"));

        final RenderingOutcome outcome = fixture.service().render(RenderingFixture.model(Role.AGGREGATE_ROOT),
            environment);

        assertThat(outcome.diagrams()).singleElement()
            .satisfies(diagram -> assertThat(diagram.spec().display().aggregatesLeft()).isTrue());
    }

    private static RenderingEnvironment withDisplay(final DisplaySettings display) {
        final RenderingEnvironment environment = RenderingFixture.environment(true, true);
        return new RenderingEnvironment(environment.configuration().withDisplay(display), environment.input(),
            environment.enhancedClasses());
    }

    @Test
    @DisplayName("renders nothing for a model with error findings")
    void shouldRenderNothingForModelWithErrors() {
        final RenderingFixture fixture = new RenderingFixture();

        final RenderingOutcome outcome = fixture.service().render(
            RenderingFixture.model(Role.AGGREGATE_ROOT, RenderingFixture.error()),
            RenderingFixture.environment(true, true));

        assertThat(outcome.diagrams()).isEmpty();
        assertThat(outcome.findings()).isEmpty();
        assertThat(fixture.calls()).isEmpty();
    }
}
