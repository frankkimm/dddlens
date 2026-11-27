package de.kimmlingen.dddlens.application.usecase;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.model.AnalysisInput;
import de.kimmlingen.dddlens.application.model.AnalysisOptions;
import de.kimmlingen.dddlens.application.model.RunOptions;
import de.kimmlingen.dddlens.application.port.in.AnalysisProgress;
import de.kimmlingen.dddlens.application.port.in.AnalysisResult;
import de.kimmlingen.dddlens.application.port.in.AnalyzeWorkspaceCommand;
import de.kimmlingen.dddlens.application.port.in.WorkspaceAnalysisResult;
import de.kimmlingen.dddlens.application.port.in.WorkspaceAnalysisResult.ApplicationAnalysis;
import de.kimmlingen.dddlens.application.port.in.WorkspaceProgress.Step;
import de.kimmlingen.dddlens.application.service.WorkspacePreparationService;
import de.kimmlingen.dddlens.application.testsupport.AnalysisFixture;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.ApplicationFailure;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import de.kimmlingen.dddlens.domain.workspace.FailureStage;
import de.kimmlingen.dddlens.domain.workspace.OutputLocation;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("AnalyzeWorkspaceHandler")
class AnalyzeWorkspaceHandlerTest {

    private static final Path ROOT = Path.of("").toAbsolutePath().getRoot().resolve("docs");

    private static final Path FILE = ROOT.resolve("dddlens-workspace.yaml");

    private final AnalysisFixture fixture = new AnalysisFixture();

    private final List<String> events = new ArrayList<>();

    private final AnalysisProgress progress = new AnalysisProgress() {
        @Override
        public void applicationStarted(final String application) {
            events.add("start " + application);
        }

        @Override
        public void stepStarted(final String application, final Step step) {
            events.add(application + " " + step);
        }

        @Override
        public void applicationAnalysed(final String application, final AnalysisResult result) {
            events.add("analysed " + application + " " + result.selectedProfile());
        }

        @Override
        public void applicationFailed(final String application, final ApplicationFailure failure) {
            events.add("failed " + application + " " + failure.stage());
        }
    };

    @Test
    @DisplayName("analyses all applications and writes each configuration where the workspace file names it")
    void shouldAnalyseAllApplications() {
        final WorkspaceAnalysisResult result = handler(workspace(app("order"), app("billing")), false)
            .execute(new AnalyzeWorkspaceCommand(FILE, null, RunOptions.DEFAULT, null, progress));

        assertThat(result.applications()).extracting(ApplicationAnalysis::name).containsExactly("order", "billing");
        assertThat(fixture.written()).containsOnlyKeys(ROOT.resolve("order/dddlens.yaml"),
            ROOT.resolve("billing/dddlens.yaml"));
        assertThat(fixture.documents()).contains(ROOT.resolve("out/order/analysis/analysis-report.md"));
        assertThat(events).containsExactly("start order", "order RESOLUTION", "order ANALYSIS",
            "analysed order test", "start billing", "billing RESOLUTION", "billing ANALYSIS",
            "analysed billing test");
        assertThat(result.failed()).isFalse();
        assertThat(result.partial()).isFalse();
        assertThat(result.workspaceFile()).isEqualTo(FILE);
    }

    @Test
    @DisplayName("analyses the selected applications only; an existing configuration gets a proposal next to it")
    void shouldAnalyseSelectedApplications() {
        fixture.existing(ROOT.resolve("billing/dddlens.yaml"));

        final WorkspaceAnalysisResult result = handler(workspace(app("order"), app("billing")), false)
            .execute(new AnalyzeWorkspaceCommand(FILE, Set.of("billing"), null, null, null));

        assertThat(result.applications()).singleElement().satisfies(application -> {
            assertThat(application.name()).isEqualTo("billing");
            assertThat(application.result().proposalFile()).isEqualTo(ROOT.resolve(
                "out/billing/analysis/dddlens.proposed.yaml"));
        });
    }

    @Test
    @DisplayName("a failed application does not stop the others")
    void shouldGoOnAfterFailure() {
        final WorkspaceAnalysisResult result = handler(workspace(app("order"), app("billing")), true)
            .execute(new AnalyzeWorkspaceCommand(FILE, null, null, null, progress));

        assertThat(result.applications()).extracting(application -> application.failure() == null)
            .containsExactly(false, true);
        assertThat(result.failed()).isTrue();
        assertThat(events).contains("failed order RESOLUTION", "analysed billing test");
    }

    @Test
    @DisplayName("passes a given base package for one application; failures from the input count apart")
    void shouldPassBasePackageAndCountInvalidInput() {
        final WorkspaceAnalysisResult result = handler(workspace(app("order")), false)
            .execute(new AnalyzeWorkspaceCommand(FILE, null, null, new AnalysisOptions(null, "org.unknown", null),
                progress));

        assertThat(result.applications()).singleElement().satisfies(application ->
            assertThat(application.failure()).isNull());
        assertThat(result.invalidInput()).isFalse();
        assertThat(new WorkspaceAnalysisResult(FILE, List.of(new ApplicationAnalysis("x", null, null,
            ApplicationFailure.of(FailureStage.CONFIGURATION, "base"), true))).invalidInput()).isTrue();
    }

    @Test
    @DisplayName("takes the base package the workspace file names for an application, unless one is given")
    void shouldTakeBasePackageOfApplication() {
        final Application order = new Application("order", "1.0", List.of(ArtifactCoordinate.parse("g:order")), null,
            ROOT.resolve("order/dddlens.yaml"), new OutputLocation(ROOT.resolve("out/order"), false), null, false,
            null, null, null, "com.example.order");

        handler(workspace(order, app("billing")), false).execute(new AnalyzeWorkspaceCommand(FILE, null, null, null,
            null));

        assertThat(fixture.written().get(ROOT.resolve("order/dddlens.yaml")).configuration().basePackage())
            .isEqualTo("com.example.order");
        assertThat(fixture.written().get(ROOT.resolve("billing/dddlens.yaml")).configuration().basePackage())
            .isNotEqualTo("com.example.order");
    }

    @Test
    @DisplayName("rejects an unknown profile and a base package for more than one application")
    void shouldRejectInvalidOptions() {
        final AnalyzeWorkspaceHandler handler = handler(workspace(app("order"), app("billing")), false);

        assertThatThrownBy(() -> handler.execute(new AnalyzeWorkspaceCommand(FILE, null, null,
            new AnalysisOptions("onion", null, null), null)))
            .isInstanceOfSatisfying(DddlensException.class, e -> {
                assertThat(e.code()).isEqualTo(DddlensException.INVALID_INPUT);
                assertThat(e.getMessage()).contains("available: test");
            });
        assertThatThrownBy(() -> handler.execute(new AnalyzeWorkspaceCommand(FILE, null, null,
            new AnalysisOptions(null, "com.example", null), null)))
            .isInstanceOfSatisfying(DddlensException.class, e ->
                assertThat(e.code()).isEqualTo(DddlensException.INVALID_INPUT));
        assertThatThrownBy(() -> new ApplicationAnalysis("x", null, null, null, false))
            .isInstanceOf(IllegalArgumentException.class);
    }

    private AnalyzeWorkspaceHandler handler(final Workspace workspace, final boolean failFirst) {
        final List<String> resolved = new ArrayList<>();
        return new AnalyzeWorkspaceHandler(new WorkspacePreparationService(file -> workspace,
            (build, timeout, log, lines) -> {
                throw new IllegalStateException("no builds");
            }, (analysis, classpath, repository) -> {
                resolved.add(analysis.toString());
                if (failFirst && resolved.size() == 1) {
                    throw new DddlensException(DddlensException.UNRESOLVABLE_ARTIFACTS, "not found");
                }
                return new AnalysisInput(List.of(ROOT.resolve("classes")), List.of());
            }), fixture.service());
    }

    private static Workspace workspace(final Application... applications) {
        return new Workspace(FILE, List.of(applications));
    }

    private static Application app(final String name) {
        return new Application(name, "1.0", List.of(ArtifactCoordinate.parse("g:" + name)), null,
            ROOT.resolve(name + "/dddlens.yaml"), new OutputLocation(ROOT.resolve("out/" + name), false), null,
            false);
    }
}
