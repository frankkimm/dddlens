package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.exploration.model.view.RecordResult;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.recording.model.SettingsCommand;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A full run from the web UI recorded as exactly one commit with the files of the workspace, while other changes of
 * the repository stay as they are; the settings of the web UI in the workspace file.
 */
@DisplayName("Recording a run")
class RunAcceptanceTest {

    private static final Path EXAMPLES = Path.of(System.getProperty("examples.dir", "../dddlens-examples"))
        .toAbsolutePath().normalize();

    private static final Path WORK = Path.of("target/acceptance/run").toAbsolutePath();

    private final DddlensRunner runner = new DddlensRunner();

    private Path workspace;

    @BeforeEach
    void prepare() throws IOException, InterruptedException {
        Assumptions.assumeTrue(git(Path.of("."), "--version") == 0, "git is not installed");
        delete(WORK);
        Files.createDirectories(WORK);
        Files.writeString(WORK.resolve("order.yaml"), Files.readString(EXAMPLES.resolve("order-spring/dddlens.yaml"),
            StandardCharsets.UTF_8), StandardCharsets.UTF_8);
        workspace = WORK.resolve("dddlens-workspace.yaml");
        Files.writeString(workspace, """
            version: 1
            applications:
              - name: order
                version: 1.0.0
                directory: %s
                source: sources
                config: order.yaml
                output: out/order
            """.formatted(EXAMPLES.resolve("order-spring").toString().replace('\\', '/')), StandardCharsets.UTF_8);
        Files.writeString(WORK.resolve("notes.txt"), "notes\n", StandardCharsets.UTF_8);
        git(WORK, "init", "-q", "-b", "main");
        git(WORK, "config", "user.name", "Test");
        git(WORK, "config", "user.email", "test@example.com");
        git(WORK, "config", "commit.gpgsign", "false");
        git(WORK, "add", "-A");
        git(WORK, "commit", "-q", "-m", "start");
        runner.openWorkspace().execute(workspace);
    }

    @AfterEach
    void cleanUp() throws IOException {
        // Git writes its objects read-only; left behind they would make mvn clean fail on Windows
        delete(WORK);
    }

    @Test
    @DisplayName("records exactly one commit with the outputs and leaves a changed and a staged file as they are")
    void shouldRecordOnlyTheWorkspace() throws IOException, InterruptedException {
        Files.writeString(WORK.resolve("notes.txt"), "changed\n", StandardCharsets.UTF_8);
        Files.writeString(WORK.resolve("staged.txt"), "staged\n", StandardCharsets.UTF_8);
        git(WORK, "add", "staged.txt");

        runner.runWorkspace().execute(new RunWorkspaceCommand(workspace, null, new RunOptions(true, false, null, null),
            null));
        final RecordResult recorded = runner.recordState().execute(Set.of(), true, "Abnahme");

        assertThat(recorded.committed()).as(recorded.reason() + " " + recorded.detail()).isTrue();
        assertThat(recorded.message()).startsWith("Abnahme\n\ndddlens: ");
        assertThat(output("rev-list", "--count", "HEAD").strip()).isEqualTo("2");
        assertThat(output("show", "--name-only", "--format=", "HEAD").strip().lines())
            .isNotEmpty().allSatisfy(file -> assertThat(file).matches("out/.*|system/.*|index\\.html|dddlens-run\\.json"));
        assertThat(output("status", "--porcelain").lines()).contains(" M notes.txt", "A  staged.txt");

        final RecordResult again = runner.recordState().execute(Set.of(), true, null);
        assertThat(again.committed()).isFalse();
        assertThat(again.reason()).isEqualTo("NOTHING_CHANGED");
    }

    @Test
    @DisplayName("writes the settings of the web UI into the workspace file and keeps everything else")
    void shouldChangeTheSettings() throws IOException {
        final String before = Files.readString(workspace, StandardCharsets.UTF_8);
        final View.Settings settings = runner.loadSettings().execute();
        assertThat(settings.recording()).isTrue();
        assertThat(settings.branch()).isEqualTo("main");
        assertThat(settings.blocked()).isNull();

        final View.Settings changed = runner.changeSettings().execute(new SettingsCommand(false, true,
            "dddlens: {applications}", settings.fingerprint()));

        assertThat(changed.recording()).isFalse();
        assertThat(Files.readString(workspace, StandardCharsets.UTF_8)).isEqualTo(before.replace("applications:\n",
            "ui:\n  recording: false\n  quickRun: true\n  commitMessage: \"dddlens: {applications}\"\napplications:\n"));
        runner.openWorkspace().execute(workspace);
        assertThat(runner.loadSettings().execute().commitMessage()).isEqualTo("dddlens: {applications}");
    }

    private String output(final String... arguments) throws IOException, InterruptedException {
        final List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(arguments));
        final Process process = new ProcessBuilder(command).directory(WORK.toFile()).redirectErrorStream(true)
            .start();
        final String text = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        process.waitFor(30, TimeUnit.SECONDS);
        return text;
    }

    private static int git(final Path directory, final String... arguments) throws IOException, InterruptedException {
        final List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(arguments));
        final Process process = new ProcessBuilder(command).directory(directory.toFile()).redirectErrorStream(true)
            .start();
        process.getInputStream().readAllBytes();
        return process.waitFor(30, TimeUnit.SECONDS) ? process.exitValue() : -1;
    }

    private static void delete(final Path directory) throws IOException {
        if (Files.exists(directory)) {
            try (Stream<Path> paths = Files.walk(directory)) {
                for (final Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    path.toFile().setWritable(true);
                    Files.delete(path);
                }
            }
        }
    }
}
