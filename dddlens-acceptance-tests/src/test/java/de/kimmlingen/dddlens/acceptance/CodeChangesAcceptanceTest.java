package de.kimmlingen.dddlens.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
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
 * The changes of the code of a documented project between two states of the workspace: the project and the workspace
 * lie in repositories of their own; between the two recorded runs one commit of the project adds a use case.
 */
@DisplayName("Changes of the code between two states")
class CodeChangesAcceptanceTest {

    private static final Path EXAMPLES = Path.of(System.getProperty("examples.dir", "../dddlens-examples"))
        .toAbsolutePath().normalize();

    private static final String CANCEL =
        "src/main/java/com/example/shop/application/port/in/CancelOrderUseCase.java";

    private final DddlensRunner runner = new DddlensRunner();

    /** Outside of any repository, so that only the repositories the test creates count. */
    private Path work;

    private Path project;

    private Path documentation;

    @BeforeEach
    void prepare() throws IOException, InterruptedException {
        Assumptions.assumeTrue(git(Path.of("."), "--version") == 0, "git is not installed");
        work = Files.createTempDirectory("dddlens-code-").toRealPath();
        project = work.resolve("project");
        copy(EXAMPLES.resolve("order-adapters/src"), project.resolve("src"));
        Files.copy(EXAMPLES.resolve("order-adapters/pom.xml"), project.resolve("pom.xml"));
        init(project);
        git(project, "add", "-A");
        git(project, "commit", "-q", "-m", "order service");
        documentation = work.resolve("docs");
        Files.createDirectories(documentation);
        Files.writeString(documentation.resolve("shop.yaml"), Files.readString(EXAMPLES.resolve(
            "order-adapters/dddlens.yaml"), StandardCharsets.UTF_8).replace("\r\n", "\n"), StandardCharsets.UTF_8);
        Files.writeString(documentation.resolve("dddlens-workspace.yaml"), """
            version: 1
            applications:
              - name: shop
                version: 1.0.0
                directory: ../project
                source: sources
                config: shop.yaml
                output: out/shop
            """, StandardCharsets.UTF_8);
        init(documentation);
        git(documentation, "add", "-A");
        git(documentation, "commit", "-q", "-m", "workspace");
        runner.openWorkspace().execute(documentation.resolve("dddlens-workspace.yaml"));
    }

    @AfterEach
    void cleanUp() throws IOException {
        // Git writes its objects read-only; left behind they would make mvn clean fail on Windows
        if (work != null) {
            delete(work);
        }
    }

    @Test
    @DisplayName("lists the commits of the project between two states with the changed files and their difference")
    void shouldShowTheChangesOfTheCode() throws IOException, InterruptedException {
        final String before = recordRun("first state");
        final String older = output(project, "rev-parse", "HEAD").strip();
        copy(EXAMPLES.resolve("ui-workspace/history-step/src"), project.resolve("src"));
        git(project, "add", "-A");
        git(project, "commit", "-q", "-m", "cancel orders");
        final String newer = output(project, "rev-parse", "HEAD").strip();
        final String after = recordRun("second state");

        final View.ProjectChanges changes = runner.loadCodeChanges().execute("shop", before, after).projects()
            .getFirst();

        assertThat(changes.reason()).isNull();
        assertThat(changes.fromCommit()).isEqualTo(older);
        assertThat(changes.toCommit()).isEqualTo(newer);
        assertThat(changes.commits()).extracting(View.CodeCommit::subject).containsExactly("cancel orders");
        assertThat(changes.files()).extracting(View.CodeFile::path).contains(CANCEL);
        assertThat(changes.files()).filteredOn(file -> file.path().equals(CANCEL)).first()
            .satisfies(file -> assertThat(file.added()).isPositive());

        final View.CodeDiff diff = runner.loadCodeDiff().execute("shop", before, after, CANCEL);
        assertThat(diff.excerpt()).isNotEmpty().allSatisfy(line -> assertThat(line.kind()).isIn("ADDED", "GAP"));

        assertThat(runner.loadCodeChanges().execute(null, before, before).projects().getFirst())
            .satisfies(same -> {
                assertThat(same.reason()).isNull();
                assertThat(same.commits()).isEmpty();
                assertThat(same.files()).isEmpty();
            });
        assertThat(runner.loadCodeChanges().execute("shop", before, "WORKING").projects().getFirst().commits())
            .extracting(View.CodeCommit::subject).containsExactly("cancel orders");
        assertThatThrownBy(() -> runner.loadCodeDiff().execute("shop", before, after, "../outside.txt"))
            .isInstanceOfSatisfying(DddlensException.class,
                problem -> assertThat(problem.code()).isEqualTo(DddlensException.INVALID_INPUT));

        // two states of the code name their commits themselves, as a comparison of the code opens them
        final String fromCode = "code:shop:" + older;
        final String toCode = "code:shop:" + newer;
        assertThat(runner.loadCodeChanges().execute("shop", fromCode, toCode).projects()).singleElement()
            .satisfies(code -> {
                assertThat(code.commits()).extracting(View.CodeCommit::subject).containsExactly("cancel orders");
                assertThat(code.files()).extracting(View.CodeFile::path).contains(CANCEL);
            });
        assertThat(runner.loadCodeDiff().execute("shop", fromCode, toCode, CANCEL).excerpt()).isNotEmpty();
    }

    @Test
    @DisplayName("names a commit of the project that is not in its repository")
    void shouldNameAnUnknownCommit() throws IOException, InterruptedException {
        final String before = recordRun("first state");
        // the project starts anew: the commit of the first state is gone
        delete(project.resolve(".git"));
        init(project);
        git(project, "add", "-A");
        git(project, "commit", "-q", "-m", "history rewritten");
        final String after = recordRun("second state");

        assertThat(runner.loadCodeChanges().execute("shop", before, after).projects().getFirst().reason())
            .isEqualTo("UNKNOWN_COMMIT");
    }

    private String recordRun(final String message) throws IOException, InterruptedException {
        runner.runWorkspace().execute(new RunWorkspaceCommand(documentation.resolve("dddlens-workspace.yaml"), null,
            new RunOptions(true, false, null, null), null));
        git(documentation, "add", "-A");
        git(documentation, "commit", "-q", "-m", message);
        return output(documentation, "rev-parse", "HEAD").strip();
    }

    private static void init(final Path directory) throws IOException, InterruptedException {
        git(directory, "init", "-q", "-b", "main");
        git(directory, "config", "user.name", "Test");
        git(directory, "config", "user.email", "test@example.com");
        git(directory, "config", "commit.gpgsign", "false");
    }

    private static String output(final Path directory, final String... arguments)
            throws IOException, InterruptedException {
        final List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(arguments));
        final Process process = new ProcessBuilder(command).directory(directory.toFile()).redirectErrorStream(true)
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
