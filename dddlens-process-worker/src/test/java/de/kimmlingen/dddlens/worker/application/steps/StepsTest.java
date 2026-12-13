package de.kimmlingen.dddlens.worker.application.steps;

import de.kimmlingen.dddlens.worker.application.model.AnalysisOutcome;
import de.kimmlingen.dddlens.worker.application.model.RecordedState;
import de.kimmlingen.dddlens.worker.application.model.WorkspaceState;
import de.kimmlingen.dddlens.worker.application.port.out.DddlensPort;
import de.kimmlingen.dddlens.worker.domain.StateComparison;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Steps of the process")
class StepsTest {

    private final FakeDddlens dddlens = new FakeDddlens();

    @Test
    @DisplayName("loading the workspace hands its applications to the analysis")
    void shouldHandTheApplicationsToTheAnalysis() {
        final Map<String, Object> result = new LoadWorkspaceStep(dddlens).perform(Map.of());

        assertThat(result).containsEntry("workspace", "shop").containsEntry("anwendungen", List.of("orders",
            "billing"));
    }

    @Test
    @DisplayName("fails to load without an open workspace")
    void shouldFailWithoutWorkspace() {
        dddlens.open = false;

        assertThatThrownBy(() -> new LoadWorkspaceStep(dddlens).perform(Map.of()))
            .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("fetching the sub-charts renders the charts of each application")
    void shouldRenderTheChartsOfEveryApplication() {
        final Map<String, Object> result = new FetchChartDependenciesStep(dddlens).perform(Map.of("anwendungen",
            List.of("orders", "billing"), "umgebung", "prod"));

        assertThat(result).containsEntry("ressourcen", 6);
        assertThat(dddlens.calls).containsExactly("tree prod orders", "tree prod billing");
        new FetchChartDependenciesStep(dddlens).perform(Map.of());
        assertThat(dddlens.calls).hasSize(2);
    }

    @Test
    @DisplayName("the analysis reports whether it finished")
    void shouldTellWhetherTheAnalysisFinished() {
        assertThat(new AnalyseApplicationStep(dddlens).perform(Map.of("anwendung", "orders")))
            .containsEntry("analysiert", true).containsEntry("status", "OK");
        assertThat(new AnalyseApplicationStep(dddlens).perform(Map.of("anwendung", "broken")))
            .containsEntry("analysiert", false).containsEntry("status", "");
    }

    @Test
    @DisplayName("the comparison takes the last state or HEAD")
    void shouldCompareWithTheLastState() {
        assertThat(new CompareStateStep(dddlens).perform(Map.of())).containsEntry("neueBefunde", true)
            .containsEntry("unterschiede", 3);
        new CompareStateStep(dddlens).perform(Map.of("letzterStand", "abc"));

        assertThat(dddlens.calls).containsExactly("compare HEAD", "compare abc");
    }

    @Test
    @DisplayName("rendering, publishing and notifying call dddlens")
    void shouldRenderPublishAndNotify() {
        final List<String> notifications = new ArrayList<>();

        assertThat(new RenderDiagramsStep(dddlens).perform(Map.of())).containsEntry("lauf", "run-1");
        assertThat(new PublishPagesStep(dddlens).perform(Map.of())).containsEntry("veroeffentlicht", true)
            .containsEntry("letzterStand", "def");
        dddlens.committed = false;
        assertThat(new PublishPagesStep(dddlens).perform(Map.of())).containsEntry("veroeffentlicht", false)
            .doesNotContainKey("letzterStand");
        assertThat(new NotifyStep(dddlens, (subject, text) -> notifications.add(subject + "|" + text)).perform(
            Map.of("anwendung", "orders"))).isEmpty();
        assertThat(notifications).containsExactly(
            "Lauf der Architekturdokumentation fehlgeschlagen: orders|line 1\nline 2");
        assertThat(dddlens.calls).contains("record " + PublishPagesStep.MESSAGE);
    }

    @Test
    @DisplayName("gives each step a job type of dddlens of its own")
    void shouldHaveOneJobTypeEach() {
        final List<DocumentationStep> steps = List.of(new LoadWorkspaceStep(dddlens),
            new FetchChartDependenciesStep(dddlens), new AnalyseApplicationStep(dddlens), new CompareStateStep(
                dddlens), new RenderDiagramsStep(dddlens), new PublishPagesStep(dddlens), new NotifyStep(dddlens,
                    (subject, text) -> { }));

        assertThat(steps).extracting(DocumentationStep::type).doesNotHaveDuplicates()
            .allMatch(type -> type.startsWith("dddlens."));
    }

    private static final class FakeDddlens implements DddlensPort {

        private final List<String> calls = new ArrayList<>();

        private boolean open = true;

        private boolean committed = true;

        @Override
        public WorkspaceState workspace() {
            return new WorkspaceState(open, "shop", List.of("orders", "billing"));
        }

        @Override
        public int deploymentResources(final String environment, final String application) {
            calls.add("tree " + environment + " " + application);
            return 3;
        }

        @Override
        public AnalysisOutcome analyse(final String application) {
            return "broken".equals(application) ? new AnalysisOutcome(application, false, null)
                : new AnalysisOutcome(application, true, "OK");
        }

        @Override
        public StateComparison compareWithWorking(final String from) {
            calls.add("compare " + from);
            return new StateComparison(from, "WORKING", 3);
        }

        @Override
        public String render() {
            return "run-1";
        }

        @Override
        public RecordedState record(final String message) {
            calls.add("record " + message);
            return committed ? new RecordedState(true, "def", null) : new RecordedState(false, null, "nothing");
        }

        @Override
        public String serverLog() {
            return "line 1\nline 2";
        }
    }
}
