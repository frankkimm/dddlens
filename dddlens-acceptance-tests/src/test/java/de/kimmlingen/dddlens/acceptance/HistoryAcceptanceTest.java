package de.kimmlingen.dddlens.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.ElementRef;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.ViewQuery;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The history of an application from the Git repository of its workspace and the comparison of two states: three
 * commits change the model export; the third adds a use case that reaches a new table.
 */
@DisplayName("History and comparison")
class HistoryAcceptanceTest {

    private static final Path EXAMPLES = Path.of(System.getProperty("examples.dir", "../dddlens-examples"))
        .toAbsolutePath().normalize();

    private static final String CANCEL = "com.example.shop.application.port.in.CancelOrderUseCase";

    private static final String READ_MODEL =
        "  - { class: application.model.OrderSummary, role: READ_MODEL, projectionOf: [domain.Order] }\n";

    private final DddlensRunner runner = new DddlensRunner();

    private Path workspace;

    /** Outside of any repository, so that only the repository the test creates counts. */
    private Path work;

    @BeforeEach
    void prepare() throws IOException, InterruptedException {
        Assumptions.assumeTrue(git(Path.of("."), "--version") == 0, "git is not installed");
        work = Files.createTempDirectory("dddlens-history-").toRealPath();
        copy(EXAMPLES.resolve("order-adapters/src"), work.resolve("app/src"));
        Files.copy(EXAMPLES.resolve("order-adapters/pom.xml"), work.resolve("app/pom.xml"));
        Files.writeString(work.resolve("history.yaml"), Files.readString(EXAMPLES.resolve("order-adapters/dddlens.yaml"),
            StandardCharsets.UTF_8).replace("\r\n", "\n"), StandardCharsets.UTF_8);
        workspace = work.resolve("dddlens-workspace.yaml");
        Files.writeString(workspace, """
            version: 1
            applications:
              - name: history
                version: 1.0.0
                directory: app
                source: sources
                config: history.yaml
                output: out/history
            """, StandardCharsets.UTF_8);
    }

    @AfterEach
    void cleanUp() throws IOException {
        // Git writes its objects read-only; left behind they would make mvn clean fail on Windows
        if (work != null) {
            delete(work);
        }
    }

    @Test
    @DisplayName("shows every commit that changed the export with key figures and compares the first with the third")
    void shouldShowHistoryAndCompare() throws IOException, InterruptedException {
        repository();
        final String first = recordRun("first state");
        final String config = Files.readString(work.resolve("history.yaml"), StandardCharsets.UTF_8);
        // another role instead of none: without the entry the profile would give it the same role again
        Files.writeString(work.resolve("history.yaml"), config.replace(READ_MODEL,
            "  - { class: application.model.OrderSummary, role: VALUE_OBJECT }\n"), StandardCharsets.UTF_8);
        final String second = recordRun("without the read model");
        copy(EXAMPLES.resolve("ui-workspace/history-step/src"), work.resolve("app/src"));
        final String third = recordRun("cancel orders");

        final View.History history = runner.loadHistory().execute("history", 0, 20);

        assertThat(history.reason()).isNull();
        assertThat(history.entries()).extracting(View.HistoryEntry::id).containsExactly(third, second, first);
        assertThat(history.entries()).allSatisfy(entry -> assertThat(entry.figures()).isNotNull());
        assertThat(history.entries().getFirst().subject()).isEqualTo("cancel orders");
        assertThat(history.entries().getFirst().project()).isEqualTo("1.0.0");
        final View.Figures before = history.entries().getLast().figures();
        final View.Figures after = history.entries().getFirst().figures();
        assertThat(after.useCases()).isEqualTo(before.useCases() + 1);
        assertThat(after.ports()).isGreaterThan(0);
        assertThat(after.aggregates()).isEqualTo(1);
        assertThat(after.largestAggregate()).isGreaterThanOrEqualTo(1);
        assertThat(runner.loadHistory().execute(null, 0, 20).entries()).hasSize(3);
        assertThat(runner.loadHistory().execute("history", 1, 1).entries()).extracting(View.HistoryEntry::id)
            .containsExactly(second);
        assertThat(runner.loadHistory().execute("history", 1, 1).more()).isTrue();

        final View.Comparison comparison = runner.loadComparison().execute(first, third);

        final ElementRef useCase = ElementRef.useCase("history", CANCEL);
        final View.Difference added = difference(comparison, useCase);
        assertThat(added.change()).isEqualTo("ADDED");
        assertThat(added.added()).extracting(ElementRef::id).contains("cancellations");
        assertThat(difference(comparison, new ElementRef(ElementRef.Kind.TABLE, null, "cancellations", null))
            .change()).isEqualTo("ADDED");
        assertThat(difference(comparison, ElementRef.application("history")).kinds())
            .contains("USE_CASES_CHANGED", "TYPES_CHANGED");
        assertThat(difference(comparison, ElementRef.type("history", "com.example.shop.application.model.OrderSummary"))
            .kinds()).contains("ROLE_CHANGED");
        assertThat(runner.loadComparison().execute(third, third).differences()).isEmpty();

        assertThat(runner.loadView().execute(new ViewQuery.At(third, new ViewQuery.UseCase("history", CANCEL))))
            .isInstanceOf(View.UseCase.class);
        assertThatThrownBy(() -> runner.loadView().execute(new ViewQuery.At(first,
            new ViewQuery.UseCase("history", CANCEL))))
            .isInstanceOfSatisfying(DddlensException.class,
                problem -> assertThat(problem.code()).isEqualTo(DddlensException.UNKNOWN_REFERENCE));
        assertThatThrownBy(() -> runner.loadComparison().execute("no-such-state", third))
            .isInstanceOfSatisfying(DddlensException.class,
                problem -> assertThat(problem.code()).isEqualTo(DddlensException.UNKNOWN_REFERENCE));
    }

    @Test
    @DisplayName("puts the working state on top and keeps an unreadable state without key figures")
    void shouldShowWorkingAndUnreadableStates() throws IOException, InterruptedException {
        repository();
        recordRun("first state");
        final Path export = work.resolve("out/history/model.json");
        final String readable = Files.readString(export, StandardCharsets.UTF_8);
        Files.writeString(export, "{\"formatVersion\": 999}", StandardCharsets.UTF_8);
        git(work, "commit", "-q", "-am", "a format of the future");
        final String unreadable = output("rev-parse", "HEAD").strip();
        Files.writeString(export, readable.replace("\"1.0.0\"", "\"1.0.1\""), StandardCharsets.UTF_8);

        final View.History history = runner.loadHistory().execute("history", 0, 20);

        assertThat(history.entries()).extracting(View.HistoryEntry::id)
            .startsWith("WORKING", unreadable).hasSize(3);
        assertThat(history.entries().getFirst().figures()).isNotNull();
        assertThat(history.entries().get(1).figures()).isNull();
        assertThat(history.entries().get(1).problem()).isNotBlank();
        assertThat(history.entries().get(2).figures()).isNotNull();
    }

    @Test
    @DisplayName("explains why there is no history outside a repository and without a commit of the outputs")
    void shouldExplainMissingHistory() throws IOException, InterruptedException {
        runner.openWorkspace().execute(workspace);
        final View.History outside = runner.loadHistory().execute("history", 0, 20);
        assertThat(outside.reason()).isEqualTo("NO_REPOSITORY");
        assertThat(outside.repository()).isNull();

        repository();
        Files.writeString(work.resolve(".gitignore"), "out/\n", StandardCharsets.UTF_8);
        git(work, "add", ".gitignore");
        git(work, "commit", "-q", "-m", "ignore outputs");
        runner.runWorkspace().execute(new RunWorkspaceCommand(workspace, null, new RunOptions(true, false, null, null),
            null));

        assertThat(runner.loadHistory().execute("history", 0, 20).reason()).isEqualTo("IGNORED");
    }

    private static View.Difference difference(final View.Comparison comparison, final ElementRef ref) {
        return comparison.differences().stream()
            .filter(difference -> difference.ref().kind() == ref.kind() && difference.ref().id().equals(ref.id()))
            .findFirst().orElseThrow(() -> new AssertionError("no difference for " + ref + " in "
                + comparison.differences().stream().map(each -> each.ref().kind() + " " + each.ref().id()).toList()));
    }

    private void repository() throws IOException, InterruptedException {
        git(work, "init", "-q", "-b", "main");
        git(work, "config", "user.name", "Test");
        git(work, "config", "user.email", "test@example.com");
        git(work, "config", "commit.gpgsign", "false");
        git(work, "add", "-A");
        git(work, "commit", "-q", "-m", "workspace");
        runner.openWorkspace().execute(workspace);
    }

    private String recordRun(final String message) throws IOException, InterruptedException {
        runner.runWorkspace().execute(new RunWorkspaceCommand(workspace, null, new RunOptions(true, false, null, null),
            null));
        git(work, "add", "-A");
        git(work, "commit", "-q", "-m", message);
        return output("rev-parse", "HEAD").strip();
    }

    private String output(final String... arguments) throws IOException, InterruptedException {
        final List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(arguments));
        final Process process = new ProcessBuilder(command).directory(work.toFile()).redirectErrorStream(true)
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

    private static void copy(final Path from, final Path to) throws IOException {
        try (Stream<Path> paths = Files.walk(from)) {
            for (final Path path : paths.toList()) {
                final Path target = to.resolve(from.relativize(path).toString());
                if (Files.isDirectory(path)) {
                    Files.createDirectories(target);
                } else {
                    Files.createDirectories(target.getParent());
                    Files.copy(path, target, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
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
