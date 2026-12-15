package de.kimmlingen.dddlens.adapter.in.cli;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.workspace.model.BuildRun;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceUseCase;
import de.kimmlingen.dddlens.domain.workspace.ApplicationFailure;
import de.kimmlingen.dddlens.domain.workspace.ApplicationResult;
import de.kimmlingen.dddlens.domain.workspace.FailureStage;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("RunCommand")
class RunCommandTest {

    private static final Path DIR = Path.of("").toAbsolutePath().resolve("docs");

    private final StringWriter out = new StringWriter();

    private final StringWriter err = new StringWriter();

    private final List<RunWorkspaceCommand> commands = new ArrayList<>();

    @Test
    @DisplayName("runs the default workspace file of the current folder")
    void shouldRunDefaultWorkspaceFile() {
        final int exit = run(results(), "run");

        assertThat(exit).isZero();
        assertThat(commands).singleElement().satisfies(command -> {
            assertThat(command.workspaceFile()).isEqualTo(Path.of("dddlens-workspace.yaml").toAbsolutePath());
            assertThat(command.applications()).isEmpty();
            assertThat(command.options().skipBuilds()).isFalse();
            assertThat(command.options().verbose()).isFalse();
            assertThat(command.options().defaultBuildTimeout()).isEqualTo(Duration.ofMinutes(30));
            assertThat(command.options().repository().localRepository()).isNull();
        });
    }

    @Test
    @DisplayName("passes file, selection and options to the use case")
    void shouldPassOptions() {
        final Path file = DIR.resolve("ws.yaml");

        run(results(), "run", file.toString(), "-a", "order", "--application", "billing", "--no-build", "-v",
            "--build-timeout", "1h30m", "--local-repository", "repo", "--settings", "settings.xml");

        assertThat(commands).singleElement().satisfies(command -> {
            assertThat(command.workspaceFile()).isEqualTo(file);
            assertThat(command.applications()).containsExactlyInAnyOrder("order", "billing");
            assertThat(command.options().skipBuilds()).isTrue();
            assertThat(command.options().verbose()).isTrue();
            assertThat(command.options().defaultBuildTimeout()).isEqualTo(Duration.ofMinutes(90));
            assertThat(command.options().repository().localRepository()).isEqualTo(Path.of("repo"));
            assertThat(command.options().repository().settings()).isEqualTo(Path.of("settings.xml"));
            assertThat(command.progress()).isInstanceOf(ConsoleProgress.class);
        });
    }

    @Test
    @DisplayName("passes the choice of sources, the folder for copies and switching off fetching")
    void shouldPassSourceOptions() {
        run(results(), "run", "--source", "classes", "--checkouts", "copies", "--no-fetch");

        assertThat(commands).singleElement().satisfies(command -> {
            assertThat(command.options().source())
                .isEqualTo(de.kimmlingen.dddlens.domain.workspace.SourceSelection.CLASSES);
            assertThat(command.options().checkouts()).isEqualTo(Path.of("copies").toAbsolutePath());
            assertThat(command.options().fetch()).isFalse();
        });
    }

    @Test
    @DisplayName("shows one line per application and a summary, and exits with 1 if an application failed")
    void shouldShowSummary() {
        final ApplicationResult order = new ApplicationResult("order", DIR.resolve("order"), null,
            DIR.resolve("order/index.html"), DIR.resolve("order/report.md"), null, null, 42, 0, 0);
        final ApplicationResult shipping = new ApplicationResult("shipping", DIR.resolve("out/shipping"), null, null,
            null, null, null, 38, 0, 3);
        final ApplicationResult billing = new ApplicationResult("billing", DIR.resolve("billing"),
            new ApplicationFailure(FailureStage.BUILD, "exit code 1", List.of("[ERROR] broken")), null, null,
            DIR.resolve("billing/build.log"), Duration.ofSeconds(3), 0, 0, 0);
        final RunWorkspaceUseCase useCase = command -> {
            commands.add(command);
            List.of(order, shipping, billing).forEach(command.progress()::applicationFinished);
            return new WorkspaceResult(command.workspaceFile(), List.of(order, shipping, billing),
                DIR.resolve("index.html"));
        };

        final int exit = run(useCase, "run", DIR.resolve("dddlens-workspace.yaml").toString());

        assertThat(exit).isEqualTo(RunCommand.FAILED);
        assertThat(out.toString().lines().toList()).containsSubsequence(
            "[order] 42 files -> order/",
            "[shipping] 38 files -> out/shipping/ (3 warning(s))",
            "[billing] failed - build: exit code 1",
            "    [ERROR] broken",
            "Summary",
            "  order     successful",
            "  shipping  with findings - 3 warning(s)",
            "  billing   failed - build: exit code 1",
            "Entry page: " + DIR.resolve("index.html"));
    }

    @Test
    @DisplayName("exits with 2 for an invalid workspace file or invalid options, and with 1 for other errors")
    void shouldMapErrorsToExitCodes() {
        final RunWorkspaceUseCase invalid = command -> {
            throw new DddlensException(DddlensException.INVALID_WORKSPACE, "ws.yaml at line 3: unknown key 'x'");
        };
        final RunWorkspaceUseCase unwritable = command -> {
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "Cannot write index.html");
        };

        assertThat(run(invalid, "run")).isEqualTo(RunCommand.INVALID_INPUT);
        assertThat(err.toString()).contains("DDDLENS-004 ws.yaml at line 3: unknown key 'x'");
        assertThat(run(unwritable, "run")).isEqualTo(RunCommand.FAILED);
        assertThat(run(results(), "run", "--build-timeout", "soon")).isEqualTo(RunCommand.INVALID_INPUT);
        assertThat(run(results(), "run", "--build-timeout", "0m")).isEqualTo(RunCommand.INVALID_INPUT);
        assertThat(run(results(), "run", "--unknown")).isEqualTo(RunCommand.INVALID_INPUT);
        assertThat(run(command -> {
            throw new IllegalStateException("unexpected");
        }, "run")).isEqualTo(RunCommand.FAILED);
        assertThat(err.toString()).contains("unexpected");
    }

    @Test
    @DisplayName("shows version and help")
    void shouldShowVersionAndHelp() {
        assertThat(run(results(), "--version")).isZero();
        assertThat(out.toString()).contains("dddlens (development)");
        assertThat(run(results(), "run", "--help")).isZero();
        assertThat(out.toString()).contains("--no-build").contains("<workspace-file>");
    }

    @Test
    @DisplayName("names the web UI next to the commands in the help and for an unknown command")
    void shouldNameTheWebUi() {
        assertThat(run(results(), "--help")).isZero();
        assertThat(out.toString()).contains("run", "install", "dddlens ui [<workspace file>]",
            "java -jar dddlens-<version>.jar ui");

        assertThat(run(results(), "unknown")).isEqualTo(2);
        assertThat(err.toString()).contains("unknown", "dddlens ui [<workspace file>]");
    }

    @Test
    @DisplayName("shows the outcome of builds, passed on build lines and where the complete build log is")
    void shouldShowBuildProgress() {
        final Path log = DIR.resolve("billing/build.log");
        final ApplicationResult billing = new ApplicationResult("billing", DIR.resolve("billing"),
            new ApplicationFailure(FailureStage.BUILD, "exit code 1", List.of("[ERROR] broken")), null, null, log,
            Duration.ofSeconds(31), 0, 0, 0);
        final RunWorkspaceUseCase useCase = command -> {
            command.progress().buildOutputLine("order", "[INFO] BUILD SUCCESS");
            command.progress().buildFinished("order",
                new BuildRun(0, false, Duration.ofSeconds(72), DIR.resolve("order/build.log"), List.of()));
            command.progress().buildFinished("billing",
                new BuildRun(1, false, Duration.ofMillis(30_600), log, List.of("[ERROR] broken")));
            command.progress().buildFinished("shipping",
                new BuildRun(-1, true, Duration.ofMinutes(30), DIR.resolve("shipping/build.log"), List.of()));
            command.progress().applicationFinished(billing);
            return new WorkspaceResult(command.workspaceFile(), List.of(billing), null);
        };

        run(useCase, "run", DIR.resolve("dddlens-workspace.yaml").toString(), "-v");

        assertThat(out.toString().lines().toList()).containsSubsequence(
            "[order] [INFO] BUILD SUCCESS",
            "[order] build ok (1m12s)",
            "[billing] build failed (exit 1, 0m31s)",
            "[shipping] build stopped at its time limit (30m00s)",
            "[billing] failed - build: exit code 1",
            "    [ERROR] broken",
            "    ... (last 1 lines; complete: billing/build.log)");
    }

    private RunWorkspaceUseCase results() {
        return command -> {
            commands.add(command);
            return new WorkspaceResult(command.workspaceFile(), List.of(), null);
        };
    }

    private int run(final RunWorkspaceUseCase useCase, final String... args) {
        return DddlensCommand.execute(args, new PrintWriter(out, true), new PrintWriter(err, true), () -> useCase);
    }
}
