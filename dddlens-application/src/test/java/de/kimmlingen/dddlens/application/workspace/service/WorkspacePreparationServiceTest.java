package de.kimmlingen.dddlens.application.workspace.service;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.workspace.model.BuildRun;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.port.out.ArtifactResolutionPort;
import de.kimmlingen.dddlens.application.workspace.port.out.BuildPort;
import de.kimmlingen.dddlens.application.workspace.port.out.ProjectRevisionPort;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import de.kimmlingen.dddlens.domain.workspace.Build;
import de.kimmlingen.dddlens.domain.workspace.FailureStage;
import de.kimmlingen.dddlens.domain.workspace.OutputLocation;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("WorkspacePreparationService")
class WorkspacePreparationServiceTest {

    private static final Path ROOT = Path.of("").toAbsolutePath().getRoot().resolve("docs");

    private static final Path FILE = ROOT.resolve("dddlens-workspace.yaml");

    private final List<String> steps = new ArrayList<>();

    private final WorkspacePreparationService.PreparationProgress progress =
        new WorkspacePreparationService.PreparationProgress() {
            @Override
            public void building(final String application) {
                steps.add(application + " BUILD");
            }

            @Override
            public void buildOutputLine(final String application, final String line) {
                steps.add(application + " line " + line);
            }

            @Override
            public void resolving(final String application) {
                steps.add(application + " RESOLUTION");
            }
        };

    private BuildPort buildPort = (build, timeout, log, lines) -> {
        lines.accept("[INFO] BUILD SUCCESS");
        return new BuildRun(0, false, Duration.ofSeconds(5), log, List.of("[INFO] BUILD SUCCESS"));
    };

    private ArtifactResolutionPort resolution = (analysis, classpath, repository) ->
        new AnalysisInput(List.of(ROOT.resolve("domain.jar")), List.of());

    @Test
    @DisplayName("builds the application, resolves its artifacts and names the application with its version")
    void shouldBuildAndResolve() {
        final var prepared = service(workspace(built(null))).prepare(built(null), new RunOptions(false, true, null, null),
            progress);

        assertThat(prepared.failed()).isFalse();
        assertThat(prepared.build().exitCode()).isZero();
        assertThat(prepared.input().provenance().applicationName()).isEqualTo("order");
        assertThat(prepared.input().provenance().applicationVersion()).isEqualTo("1");
        assertThat(steps).containsExactly("order BUILD", "order line [INFO] BUILD SUCCESS", "order RESOLUTION");
        assertThat(prepared.input().provenance().revisionCommit()).isNull();
    }

    @Test
    @DisplayName("records the state of the build folder as the state of the documented project")
    void shouldRecordTheRevisionOfTheBuildFolder() {
        final WorkspacePreparationService service = new WorkspacePreparationService(file -> workspace(built(null)),
            (build, timeout, log, lines) -> buildPort.run(build, timeout, log, lines),
            (analysis, classpath, repository) -> resolution.resolve(analysis, classpath, repository), null, null,
            directory -> directory.equals(ROOT.resolve("order-service"))
                ? Optional.of(new ProjectRevisionPort.Revision("abc123", true)) : Optional.empty());

        final var prepared = service.prepare(built(null), new RunOptions(false, false, null, null), progress);

        assertThat(prepared.input().provenance().revisionCommit()).isEqualTo("abc123");
        assertThat(prepared.input().provenance().revisionDirty()).isTrue();
        assertThat(prepared.input().provenance().applicationName()).isEqualTo("order");
    }

    @Test
    @DisplayName("keeps a failed build with the application and names command, exit code and log")
    void shouldReportFailedBuild() {
        buildPort = (build, timeout, log, lines) -> new BuildRun(1, false, Duration.ofSeconds(5), log,
            List.of("[ERROR] boom"));

        final var prepared = service(workspace(built(null))).prepare(built(null), RunOptions.DEFAULT, progress);

        assertThat(prepared.failed()).isTrue();
        assertThat(prepared.input()).isNull();
        assertThat(prepared.failure().stage()).isEqualTo(FailureStage.BUILD);
        assertThat(prepared.failure().message()).isEqualTo("build 'mvn install' ended with exit code 1; see build.log");
        assertThat(prepared.failure().logTail()).containsExactly("[ERROR] boom");
    }

    @Test
    @DisplayName("names the time limit of a build that exceeded it")
    void shouldReportTimeLimit() {
        buildPort = (build, timeout, log, lines) -> new BuildRun(-1, true, timeout, log, List.of());

        final var prepared = service(workspace(built(null))).prepare(built(Duration.ofMinutes(2)), RunOptions.DEFAULT, progress);

        assertThat(prepared.failure().message()).isEqualTo("build 'mvn install' exceeded its time limit of PT2M; see"
            + " build.log");
    }

    @Test
    @DisplayName("turns an exception of the build or the resolution into a failure of the application")
    void shouldKeepExceptionsWithTheApplication() {
        buildPort = (build, timeout, log, lines) -> {
            throw new IllegalStateException();
        };
        assertThat(service(workspace(built(null))).prepare(built(null), RunOptions.DEFAULT, progress).failure())
            .satisfies(failure -> {
                assertThat(failure.stage()).isEqualTo(FailureStage.BUILD);
                assertThat(failure.message()).isEqualTo("IllegalStateException");
            });

        resolution = (analysis, classpath, repository) -> {
            throw new DddlensException(DddlensException.UNRESOLVABLE_ARTIFACTS, "not found: g:order");
        };
        assertThat(service(workspace(built(null))).prepare(built(null), new RunOptions(true, false, null, null), progress)
            .failure()).satisfies(failure -> {
                assertThat(failure.stage()).isEqualTo(FailureStage.RESOLUTION);
                assertThat(failure.message()).isEqualTo("DDDLENS-005 not found: g:order");
            });
    }

    @Test
    @DisplayName("skips the build when builds are switched off and takes the version of the first artifact")
    void shouldResolveWithoutBuild() {
        final Application application = new Application("billing", null, List.of(ArtifactCoordinate.parse(
            "g:billing:2.0")), null, ROOT.resolve("billing/dddlens.yaml"), new OutputLocation(ROOT.resolve(
                "out/billing"), false), null, false);

        final var prepared = service(workspace(built(null))).prepare(application, RunOptions.DEFAULT, progress);

        assertThat(prepared.build()).isNull();
        assertThat(prepared.input().provenance().applicationVersion()).isEqualTo("2.0");
        assertThat(steps).containsExactly("billing RESOLUTION");
    }

    @Test
    @DisplayName("loads and checks the workspace file and selects applications by name")
    void shouldLoadAndSelect() {
        final Workspace workspace = workspace(built(null));
        final WorkspacePreparationService service = service(workspace);

        assertThat(service.load(FILE)).isEqualTo(workspace);
        assertThat(service.select(workspace, Set.of("order")).applications()).hasSize(1);
        assertThatThrownBy(() -> service.select(workspace, Set.of("unknown")))
            .isInstanceOf(DddlensException.class)
            .satisfies(e -> assertThat(((DddlensException) e).code()).isEqualTo(DddlensException.INVALID_WORKSPACE));
        assertThatThrownBy(() -> service(workspace(built(null), built(null))).load(FILE))
            .isInstanceOf(DddlensException.class).hasMessageContaining("Invalid workspace");
    }

    @Test
    @DisplayName("names files relative to the output directory and a missing file as the report")
    void shouldNameFilesRelativeToOutput() {
        assertThat(WorkspacePreparationService.inOutput(ROOT, ROOT.resolve("a/b.md"))).isEqualTo("a/b.md");
        assertThat(WorkspacePreparationService.inOutput(ROOT, null)).isEqualTo("the report");
        assertThat(WorkspacePreparationService.inOutput(ROOT.resolve("x"), ROOT.resolve("y.md")))
            .isEqualTo(ROOT.resolve("y.md").toString());
        assertThatThrownBy(() -> new WorkspacePreparationService.Preparation(null, null, null))
            .isInstanceOf(IllegalArgumentException.class);
    }

    private WorkspacePreparationService service(final Workspace workspace) {
        return new WorkspacePreparationService(file -> workspace, (build, timeout, log, lines) ->
            buildPort.run(build, timeout, log, lines), (analysis, classpath, repository) ->
            resolution.resolve(analysis, classpath, repository));
    }

    private static Workspace workspace(final Application... applications) {
        return new Workspace(FILE, List.of(applications));
    }

    private static Application built(final Duration timeout) {
        return new Application("order", "1", List.of(ArtifactCoordinate.parse("g:order")), null,
            ROOT.resolve("order/dddlens.yaml"), new OutputLocation(ROOT.resolve("out/order"), false),
            new Build(ROOT.resolve("order-service"), "mvn install", timeout), false);
    }
}
