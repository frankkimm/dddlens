package de.kimmlingen.dddlens.adapter.out.process;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.workspace.model.BuildRun;
import de.kimmlingen.dddlens.domain.workspace.Build;
import de.kimmlingen.dddlens.testsupport.TestFolders;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("ProcessBuildAdapter")
class ProcessBuildAdapterTest {

    private static final Duration ENOUGH = Duration.ofMinutes(1);

    /** Removed by {@link #removeTemp()}: a stopped child process may hold the log for a moment on Windows. */
    @TempDir(cleanup = CleanupMode.NEVER)
    private Path temp;

    private final List<String> lines = Collections.synchronizedList(new ArrayList<>());

    @AfterEach
    void removeTemp() {
        TestFolders.deleteQuietly(temp);
    }

    private final ProcessBuildAdapter adapter = new ProcessBuildAdapter();

    @Test
    @DisplayName("runs the command in the project directory and writes standard and error output to the log")
    void shouldRunSuccessfulBuild() throws Exception {
        final Path project = Files.createDirectories(temp.resolve("project"));
        final Path log = temp.resolve("out/order/build.log");

        final BuildRun run = adapter.run(new Build(project, helper("ok"), null), ENOUGH, log, lines::add);

        assertThat(run.successful()).isTrue();
        assertThat(run.exitCode()).isZero();
        assertThat(run.timedOut()).isFalse();
        assertThat(run.duration()).isPositive();
        assertThat(run.log()).isEqualTo(log);
        assertThat(project.resolve("built.marker")).exists();
        assertThat(lines).contains("[INFO] Building order", "[WARNING] deprecated API", "[INFO] BUILD SUCCESS");
        assertThat(Files.readAllLines(log, StandardCharsets.UTF_8)).containsExactlyInAnyOrderElementsOf(lines);
        assertThat(run.tail()).containsExactlyElementsOf(lines);
    }

    @Test
    @DisplayName("reports a failing command with its exit code and only the last 20 lines")
    void shouldReportFailingBuild() throws Exception {
        final Path log = temp.resolve("build.log");

        final BuildRun run = adapter.run(new Build(temp, helper("fail"), null), ENOUGH, log, lines::add);

        assertThat(run.successful()).isFalse();
        assertThat(run.exitCode()).isEqualTo(1);
        assertThat(run.timedOut()).isFalse();
        assertThat(run.tail()).hasSize(BuildRun.TAIL_LINES)
            .containsExactlyElementsOf(IntStream.rangeClosed(11, 30).mapToObj(i -> "line " + i).toList());
        assertThat(lines).hasSize(30);
        assertThat(Files.readAllLines(log, StandardCharsets.UTF_8)).hasSize(30).startsWith("line 1");
    }

    @Test
    @DisplayName("stops the command together with its child processes at the time limit")
    void shouldStopBuildAtTimeLimit() {
        final BuildRun run = adapter.run(new Build(temp, helper("hang"), null), Duration.ofSeconds(2),
            temp.resolve("build.log"), lines::add);

        assertThat(run.timedOut()).isTrue();
        assertThat(run.successful()).isFalse();
        assertThat(run.exitCode()).isEqualTo(-1);
        // the output ends only when the child process holding it is gone as well
        assertThat(run.duration()).isLessThan(Duration.ofSeconds(10));
        assertThat(lines).contains("waiting");
    }

    @Test
    @DisplayName("refuses a project directory that does not exist")
    void shouldRejectMissingProjectDirectory() {
        final Path missing = temp.resolve("missing");

        assertThatThrownBy(() -> adapter.run(new Build(missing, "mvn install", null), ENOUGH,
            temp.resolve("build.log"), lines::add))
            .isInstanceOf(DddlensException.class)
            .hasMessageContaining(DddlensException.BUILD_FAILED)
            .hasMessageContaining(missing.toString());
        assertThat(temp.resolve("build.log")).doesNotExist();
    }

    @Test
    @DisplayName("refuses to start when the folder of the log cannot be created")
    void shouldRejectUnwritableLog() throws Exception {
        final Path file = Files.writeString(temp.resolve("taken"), "a file, not a folder");

        assertThatThrownBy(() -> adapter.run(new Build(temp, helper("ok"), null), ENOUGH,
            file.resolve("build.log"), lines::add))
            .isInstanceOf(DddlensException.class)
            .hasMessageContaining(DddlensException.BUILD_FAILED)
            .hasMessageContaining("Cannot start");
        assertThat(temp.resolve("built.marker")).doesNotExist();
    }

    @Test
    @DisplayName("stops the command when the waiting thread is interrupted")
    void shouldStopBuildWhenInterrupted() throws Exception {
        final AtomicReference<Throwable> failure = new AtomicReference<>();
        final Thread runner = Thread.ofPlatform().start(() -> {
            try {
                adapter.run(new Build(temp, helper("hang"), null), ENOUGH, temp.resolve("build.log"), lines::add);
            } catch (final DddlensException e) {
                failure.set(e);
            }
        });
        final long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        while (!lines.contains("waiting") && System.nanoTime() < deadline) {
            Thread.sleep(50);
        }

        runner.interrupt();
        runner.join(Duration.ofSeconds(30));

        assertThat(runner.isAlive()).isFalse();
        assertThat(failure.get()).isInstanceOf(DddlensException.class).hasMessageContaining("Interrupted");
    }

    @Test
    @DisplayName("uses cmd.exe on Windows and /bin/sh elsewhere")
    void shouldChooseShellOfSystem() {
        assertThat(ShellCommand.of("mvn -q install", true)).containsExactly("cmd.exe", "/c", "mvn -q install");
        assertThat(ShellCommand.of("mvn -q install", false)).containsExactly("/bin/sh", "-c", "mvn -q install");
        assertThat(ShellCommand.of("mvn")).hasSize(3).last().isEqualTo("mvn");
    }

    private static String helper(final String mode) {
        final Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        final String classes;
        try {
            classes = Path.of(BuildHelperMain.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                .toString();
        } catch (final URISyntaxException e) {
            throw new IllegalStateException(e);
        }
        return quote(java.toString()) + " -cp " + quote(classes) + " " + BuildHelperMain.class.getName() + " "
            + mode;
    }

    private static String quote(final String path) {
        return path.contains(" ") ? "\"" + path + "\"" : path;
    }
}
