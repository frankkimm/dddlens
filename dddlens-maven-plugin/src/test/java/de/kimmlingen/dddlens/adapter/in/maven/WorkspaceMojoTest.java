package de.kimmlingen.dddlens.adapter.in.maven;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.workspace.model.BuildRun;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceUseCase;
import de.kimmlingen.dddlens.application.workspace.port.in.WorkspaceProgress.Step;
import de.kimmlingen.dddlens.domain.workspace.ApplicationFailure;
import de.kimmlingen.dddlens.domain.workspace.ApplicationResult;
import de.kimmlingen.dddlens.domain.workspace.FailureStage;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugin.logging.SystemStreamLog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("WorkspaceMojo")
class WorkspaceMojoTest {

    private static final Path DIR = Path.of("").toAbsolutePath().resolve("docs");

    private final List<RunWorkspaceCommand> commands = new ArrayList<>();

    private final RecordingLog log = new RecordingLog();

    @Test
    @DisplayName("runs the default workspace file of the current folder with default options")
    void shouldRunDefaultWorkspaceFile() throws Exception {
        mojo(results()).execute();

        assertThat(commands).singleElement().satisfies(command -> {
            assertThat(command.workspaceFile()).isEqualTo(Path.of("dddlens-workspace.yaml").toAbsolutePath());
            assertThat(command.applications()).isEmpty();
            assertThat(command.options().skipBuilds()).isFalse();
            assertThat(command.options().verbose()).isFalse();
            assertThat(command.options().defaultBuildTimeout()).isEqualTo(Duration.ofMinutes(30));
            assertThat(command.options().repository().localRepository()).isNull();
            assertThat(command.progress()).isInstanceOf(MavenLogProgress.class);
        });
    }

    @Test
    @DisplayName("passes file, selection and options to the use case")
    void shouldPassParameters() throws Exception {
        final WorkspaceMojo mojo = mojo(results());
        set(mojo, "workspace", DIR.resolve("ws.yaml").toFile());
        set(mojo, "applications", List.of("order", "billing"));
        set(mojo, "noBuild", true);
        set(mojo, "verbose", true);
        set(mojo, "buildTimeout", "1h30m");

        mojo.execute();

        assertThat(commands).singleElement().satisfies(command -> {
            assertThat(command.workspaceFile()).isEqualTo(DIR.resolve("ws.yaml"));
            assertThat(command.applications()).containsExactlyInAnyOrder("order", "billing");
            assertThat(command.options().skipBuilds()).isTrue();
            assertThat(command.options().verbose()).isTrue();
            assertThat(command.options().defaultBuildTimeout()).isEqualTo(Duration.ofMinutes(90));
        });
    }

    @Test
    @DisplayName("logs progress and summary and fails after all applications if one failed")
    void shouldFailAfterAllApplications() {
        final ApplicationResult order = new ApplicationResult("order", DIR.resolve("order"), null,
            DIR.resolve("order/index.html"), DIR.resolve("order/report.md"), null, null, 42, 0, 0);
        final ApplicationResult shipping = new ApplicationResult("shipping", DIR.resolve("out/shipping"), null, null,
            null, null, null, 38, 0, 3);
        final ApplicationResult billing = new ApplicationResult("billing", DIR.resolve("billing"),
            new ApplicationFailure(FailureStage.BUILD, "exit code 1", List.of("[ERROR] broken")), null, null,
            DIR.resolve("billing/build.log"), Duration.ofSeconds(31), 0, 0, 0);
        final RunWorkspaceUseCase useCase = command -> {
            command.progress().buildOutputLine("order", "[INFO] BUILD SUCCESS");
            command.progress().buildFinished("order",
                new BuildRun(0, false, Duration.ofSeconds(72), DIR.resolve("order/build.log"), List.of()));
            command.progress().buildFinished("billing",
                new BuildRun(1, false, Duration.ofSeconds(31), DIR.resolve("billing/build.log"), List.of()));
            command.progress().buildFinished("shipping",
                new BuildRun(-1, true, Duration.ofMinutes(30), DIR.resolve("shipping/build.log"), List.of()));
            List.of(order, shipping, billing).forEach(command.progress()::applicationFinished);
            return new WorkspaceResult(command.workspaceFile(), List.of(order, shipping, billing),
                DIR.resolve("index.html"));
        };
        final WorkspaceMojo mojo = mojo(useCase);
        set(mojo, "workspace", DIR.resolve("dddlens-workspace.yaml").toFile());

        assertThatThrownBy(mojo::execute).isInstanceOf(MojoFailureException.class)
            .hasMessageContaining("billing   failed – build: exit code 1");
        assertThat(log.lines).containsSubsequence(
            "info [order] [INFO] BUILD SUCCESS",
            "info [order] build ok (1m12s)",
            "error [billing] build failed (exit 1, 0m31s)",
            "error [shipping] build stopped at its time limit (30m00s)",
            "info [order] 42 files → order/",
            "warn [shipping] 38 files → out/shipping/ (3 warning(s))",
            "error [billing] failed – build: exit code 1",
            "error     [ERROR] broken",
            "error     … (last 1 lines; complete: billing/build.log)",
            "info Summary",
            "info   order     successful",
            "info   shipping  with findings – 3 warning(s)",
            "info   billing   failed – build: exit code 1",
            "info Entry page: " + DIR.resolve("index.html"));
    }

    @Test
    @DisplayName("ends at once for an invalid workspace file or build timeout")
    void shouldRejectInvalidInput() {
        final WorkspaceMojo invalid = mojo(command -> {
            throw new DddlensException(DddlensException.INVALID_WORKSPACE, "ws.yaml at line 3: unknown key 'x'");
        });
        final WorkspaceMojo timeout = mojo(results());
        set(timeout, "buildTimeout", "soon");
        final WorkspaceMojo zero = mojo(results());
        set(zero, "buildTimeout", "0m");

        assertThatThrownBy(invalid::execute).isInstanceOf(MojoExecutionException.class)
            .hasMessageContaining("DDDLENS-004 ws.yaml at line 3");
        assertThatThrownBy(timeout::execute).isInstanceOf(MojoExecutionException.class)
            .hasMessageContaining("dddlens.buildTimeout");
        assertThatThrownBy(zero::execute).isInstanceOf(MojoExecutionException.class)
            .hasMessageContaining("positive");
        assertThat(commands).isEmpty();
    }

    @Test
    @DisplayName("logs every step and, during long builds, a sign of life every 30 seconds with the module")
    void shouldLogStepsAndSignsOfLife() {
        final AtomicLong clock = new AtomicLong();
        final MavenLogProgress progress = new MavenLogProgress(log, DIR, clock::get);

        progress.stepStarted("core", Step.BUILD);
        clock.addAndGet(Duration.ofSeconds(10).toNanos());
        progress.buildActivity("core", "[INFO] Building order-domain 1.0.0-SNAPSHOT [1/9]");
        clock.addAndGet(Duration.ofSeconds(25).toNanos());
        progress.buildActivity("core", "[INFO] Building order-application 1.0.0-SNAPSHOT [2/9]");
        clock.addAndGet(Duration.ofSeconds(5).toNanos());
        progress.buildActivity("core", "[INFO] compiling");
        progress.stepStarted("core", Step.RESOLUTION);
        progress.stepStarted("core", Step.ANALYSIS);
        progress.stepStarted("core", Step.OUTPUT);

        assertThat(log.lines).containsExactly(
            "info [core] building …",
            "info [core] still building (0m35s, order-application [2/9])",
            "info [core] resolving artifacts …",
            "info [core] analysing …",
            "info [core] writing outputs …");
    }

    @Test
    @DisplayName("does nothing when skipped")
    void shouldSkip() throws Exception {
        final WorkspaceMojo mojo = mojo(results());
        set(mojo, "skip", true);

        mojo.execute();

        assertThat(commands).isEmpty();
        assertThat(log.lines).containsExactly("info dddlens skipped.");
    }

    @Test
    @DisplayName("wires the use case of the composition root only when the goal runs")
    void shouldCreateDefaultGoal() {
        assertThat(new WorkspaceMojo()).isNotNull();
    }

    private RunWorkspaceUseCase results() {
        return command -> {
            commands.add(command);
            return new WorkspaceResult(command.workspaceFile(), List.of(), null);
        };
    }

    private WorkspaceMojo mojo(final RunWorkspaceUseCase useCase) {
        final WorkspaceMojo mojo = new WorkspaceMojo(() -> useCase);
        mojo.setLog(log);
        return mojo;
    }

    private static void set(final Object target, final String name, final Object value) {
        try {
            final Field field = WorkspaceMojo.class.getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (final ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Keeps the logged lines with their level.
     */
    private static final class RecordingLog extends SystemStreamLog {

        private final List<String> lines = new ArrayList<>();

        @Override
        public void info(final CharSequence content) {
            lines.add("info " + content);
        }

        @Override
        public void warn(final CharSequence content) {
            lines.add("warn " + content);
        }

        @Override
        public void error(final CharSequence content) {
            lines.add("error " + content);
        }
    }
}
