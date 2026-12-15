package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.comparison.model.CodeStates;
import de.kimmlingen.dddlens.application.comparison.model.CodeStatesDiff;
import de.kimmlingen.dddlens.application.comparison.model.DiffOutput;
import de.kimmlingen.dddlens.application.comparison.port.in.CheckCodeStateUseCase;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareCodeStatesCommand;
import de.kimmlingen.dddlens.application.comparison.port.in.LoadCodeStatesUseCase;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.ApplicationFiles;
import de.kimmlingen.dddlens.application.exploration.port.in.LoadApplicationFilesUseCase;
import de.kimmlingen.dddlens.application.exploration.port.in.ReadApplicationFileUseCase;
import de.kimmlingen.dddlens.application.workspace.model.ClearedCopies;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.port.in.ClearCopiesUseCase;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.workspace.ApplicationResult;
import de.kimmlingen.dddlens.domain.workspace.SourceSelection;
import de.kimmlingen.dddlens.testsupport.TestFolders;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Two states of the code of an application compared, and a fixed state analysed: the project is a copy of an example,
 * made a git repository with a branch that adds a value object. The project directory is only read.
 */
@DisplayName("States of the code: comparing two and fixing one")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CodeStatesAcceptanceTest {

    private static final Path EXAMPLES = Path.of(System.getProperty("examples.dir", "../dddlens-examples"));

    private static final Path WORK = Path.of("target/acceptance/code-states").toAbsolutePath();

    private static final Path PROJECT = WORK.resolve("project/order-adapters");

    private static final String ADDED = "Discount";

    private static String mainCommit;

    private static String featureCommit;

    @BeforeAll
    static void createProject() throws Exception {
        assertThat(TestFolders.deleteQuietly(WORK)).as("folder of an earlier run removed").isTrue();
        copy(EXAMPLES.resolve("order-adapters/src"), PROJECT.resolve("src"));
        Files.copy(EXAMPLES.resolve("order-adapters/pom.xml"), PROJECT.resolve("pom.xml"));
        Files.copy(EXAMPLES.resolve("order-adapters/dddlens.yaml"), PROJECT.resolve("dddlens.yaml"));
        git(PROJECT, "init", "--quiet", "--initial-branch=main");
        git(PROJECT, "config", "user.email", "test@example.com");
        git(PROJECT, "config", "user.name", "Test");
        git(PROJECT, "add", ".");
        git(PROJECT, "commit", "--quiet", "-m", "example");
        mainCommit = git(PROJECT, "rev-parse", "HEAD").strip();
        git(PROJECT, "checkout", "--quiet", "-b", "feature/discount");
        Files.writeString(PROJECT.resolve("src/main/java/com/example/shop/domain/" + ADDED + ".java"), """
            package com.example.shop.domain;

            /** A discount on an order. */
            public record Discount(int percent) {
            }
            """, StandardCharsets.UTF_8);
        git(PROJECT, "add", ".");
        git(PROJECT, "commit", "--quiet", "-m", "discount");
        featureCommit = git(PROJECT, "rev-parse", "HEAD").strip();
    }

    /**
     * Git writes its objects read-only; on Windows a later {@code mvn clean} could not delete them.
     */
    @AfterAll
    static void makeWritable() {
        TestFolders.makeWritable(WORK);
    }

    @Test
    @Order(1)
    @DisplayName("compares a branch with main, leaves the project as it is and reuses the copies a second time")
    void shouldCompareTwoStates() throws Exception {
        final Path workspace = workspace("compare", null);

        final CodeStatesDiff first = compare(workspace, "main", "feature/discount");
        final CodeStatesDiff second = compare(workspace, "main", "feature/discount");

        assertThat(first.from().commit()).isEqualTo(mainCommit);
        assertThat(first.to().commit()).isEqualTo(featureCommit);
        assertThat(first.diff().report().content()).contains(ADDED);
        assertThat(first.diff().diff().empty()).isFalse();
        assertThat(first.from().reused()).isFalse();
        assertThat(second.from().reused()).isTrue();
        assertThat(second.to().reused()).isTrue();
        assertThat(second.diff().report().content()).isEqualTo(first.diff().report().content());
        assertThat(git(PROJECT, "status", "--porcelain")).as("project directory unchanged").isBlank();
        assertThat(git(PROJECT, "rev-parse", "--abbrev-ref", "HEAD").strip()).isEqualTo("feature/discount");
        assertThat(git(PROJECT, "worktree", "list").lines()).as("no worktree of the project").hasSize(1);
        assertThat(compare(workspace, "feature/discount", null).sameCommit()).as("HEAD is the branch").isTrue();
    }

    @Test
    @Order(2)
    @DisplayName("documents a fixed commit in its copy, or what the directory has checked out with current")
    void shouldAnalyseTheFixedState() throws Exception {
        final Path workspace = workspace("fixed", mainCommit);

        // both runs write the same output folder: each export is read right after its run
        final ApplicationResult fixed = run(workspace, false);
        final String fixedExport = Files.readString(fixed.outputDirectory().resolve("model.json"),
            StandardCharsets.UTF_8);
        final ApplicationResult current = run(workspace, true);
        final String currentExport = Files.readString(current.outputDirectory().resolve("model.json"),
            StandardCharsets.UTF_8);

        assertThat(fixed.failure()).isNull();
        assertThat(fixedExport).contains("\"commit\": \"" + mainCommit + "\"").doesNotContain("domain." + ADDED);
        assertThat(current.failure()).isNull();
        assertThat(currentExport).contains("\"commit\": \"" + featureCommit + "\"", "domain." + ADDED);
    }

    @Test
    @Order(2)
    @DisplayName("links a fixed state analysed in its copy to the repository of the project directory")
    void shouldLinkTheFixedStateToTheRepositoryOfTheProject() throws Exception {
        final Path workspace = workspace("fixed-origin", mainCommit);
        git(PROJECT, "remote", "add", "origin", "https://github.com/example/shop.git");
        try {
            final ApplicationResult fixed = run(workspace, false);

            assertThat(fixed.failure()).isNull();
            assertThat(Files.readString(fixed.outputDirectory().resolve("model.json"), StandardCharsets.UTF_8))
                .contains("\"commit\": \"" + mainCommit + "\"", "\"repository\": \"https://github.com/example/shop\"")
                .doesNotContain("file:");
        } finally {
            git(PROJECT, "remote", "remove", "origin");
        }
    }

    @Test
    @Order(2)
    @DisplayName("takes the project directory itself when it is at the fixed commit, without copy")
    void shouldTakeTheDirectoryAtTheFixedCommit() throws Exception {
        final Path workspace = workspace("at-head", featureCommit);
        final String text = Files.readString(workspace, StandardCharsets.UTF_8).replace("checkouts: ../copies",
            "checkouts: ../copies-at-head");
        Files.writeString(workspace, text, StandardCharsets.UTF_8);

        final ApplicationResult result = run(workspace, false);

        assertThat(result.failure()).isNull();
        assertThat(Files.readString(result.outputDirectory().resolve("model.json"), StandardCharsets.UTF_8))
            .contains("\"commit\": \"" + featureCommit + "\"", "domain." + ADDED);
        assertThat(WORK.resolve("copies-at-head")).doesNotExist();
    }

    @Test
    @Order(3)
    @DisplayName("lists the copies with size and keeps the one of a fixed state when clearing")
    void shouldClearCopies() throws Exception {
        final Path workspace = workspace("fixed", mainCommit);
        final DddlensRunner runner = new DddlensRunner();

        final ClearedCopies listed = runner.clearCopies().execute(
            new ClearCopiesUseCase.ClearCopiesCommand(workspace, null, true, false));
        final ClearedCopies cleared = runner.clearCopies().execute(
            new ClearCopiesUseCase.ClearCopiesCommand(workspace, null, false, false));

        assertThat(listed.copies()).isNotEmpty().allSatisfy(copy -> assertThat(copy.bytes()).isPositive());
        assertThat(listed.kept()).extracting(copy -> copy.commit()).containsExactly(mainCommit);
        assertThat(cleared.removed()).extracting(copy -> copy.commit()).doesNotContain(mainCommit);
        assertThat(runner.clearCopies().execute(new ClearCopiesUseCase.ClearCopiesCommand(workspace, null, true, false))
            .copies()).extracting(copy -> copy.commit()).containsExactly(mainCommit);
    }

    @Test
    @Order(4)
    @DisplayName("runs the build command in the copy of a state, not in the project directory")
    void shouldBuildInTheCopy() throws Exception {
        final Path workspace = workspace("build", null);
        // the build names the folder it runs in; the analysis then reads the sources, as the copy has no classes
        Files.writeString(workspace, Files.readString(workspace, StandardCharsets.UTF_8).replace("    source: sources\n",
            "    build:\n      directory: " + slashes(PROJECT) + "\n      command: git rev-parse --show-toplevel\n"),
            StandardCharsets.UTF_8);

        final CodeStatesDiff diff = new DddlensRunner().compareCodeStates().execute(new CompareCodeStatesCommand(
            workspace, "order-adapters", "main", "feature/discount", RunOptions.DEFAULT, Set.of(), null, null));

        final String log = Files.readString(diff.to().output().resolve("build.log"), StandardCharsets.UTF_8);
        assertThat(log).contains("states").doesNotContain(slashes(PROJECT) + "\n");
        assertThat(diff.diff().report().content()).contains(ADDED);
    }

    @Test
    @Order(5)
    @DisplayName("writes the analysed commit into the workspace file when a run is recorded")
    void shouldFixTheCommitWhenRecording() throws Exception {
        final Path workspace = workspace("recorded", null);
        final Path folder = workspace.getParent();
        git(folder, "init", "--quiet", "--initial-branch=main");
        git(folder, "config", "user.email", "test@example.com");
        git(folder, "config", "user.name", "Test");
        git(folder, "config", "commit.gpgsign", "false");
        git(folder, "add", "-A");
        git(folder, "commit", "--quiet", "-m", "start");
        final DddlensRunner runner = new DddlensRunner();
        runner.openWorkspace().execute(workspace);

        runner.runWorkspace().execute(new RunWorkspaceCommand(workspace, null, new RunOptions(true, false, null, null),
            null));
        final var recorded = runner.recordState().execute(Set.of(), true, null);

        assertThat(recorded.committed()).as(recorded.reason() + " " + recorded.detail()).isTrue();
        assertThat(Files.readString(workspace, StandardCharsets.UTF_8))
            .contains("    directory: " + slashes(PROJECT) + "\n    commit: " + featureCommit + "\n");
        assertThat(git(folder, "show", "--name-only", "--format=", "HEAD")).contains("dddlens-workspace.yaml");
    }

    @Test
    @Order(7)
    @DisplayName("offers branches and commits of the project to choose from and checks a state as typed")
    void shouldOfferAndCheckStates() throws Exception {
        final Path workspace = workspace("choose", null);
        final DddlensRunner runner = new DddlensRunner();

        final CodeStates states = runner.loadCodeStates().execute(new LoadCodeStatesUseCase.CodeStatesQuery(
            workspace, "order-adapters"));
        final CodeStates.Check main = runner.checkCodeState().execute(new CheckCodeStateUseCase.CheckStateQuery(
            workspace, "order-adapters", "main"));
        final CodeStates.Check parent = runner.checkCodeState().execute(new CheckCodeStateUseCase.CheckStateQuery(
            workspace, "order-adapters", "feature/discount^1"));
        final CodeStates.Check unknown = runner.checkCodeState().execute(new CheckCodeStateUseCase.CheckStateQuery(
            workspace, "order-adapters", "gibt-es-nicht"));

        assertThat(states.branches()).extracting(CodeStates.CodeState::name)
            .contains("main", "feature/discount");
        assertThat(states.commits()).extracting(CodeStates.CodeState::subject).contains("example");
        assertThat(main.found().commit()).isEqualTo(mainCommit);
        assertThat(main.found().subject()).isEqualTo("example");
        assertThat(parent.found().commit()).isEqualTo(mainCommit);
        assertThat(unknown.found()).isNull();
        assertThat(unknown.problem()).contains("gibt-es-nicht");
    }

    @Test
    @Order(8)
    @DisplayName("shows configuration, workspace file and model export of an application and nothing else")
    void shouldShowTheFilesOfAnApplication() throws Exception {
        final Path workspace = workspace("files", null);
        run(workspace, true);
        final DddlensRunner runner = new DddlensRunner();
        final LoadApplicationFilesUseCase files = runner.loadApplicationFiles();
        final ReadApplicationFileUseCase read = runner.readApplicationFile();

        final ApplicationFiles listed = files.execute(workspace, "order-adapters");
        final ApplicationFiles.Content configuration = read.execute(new ReadApplicationFileUseCase.ReadFileQuery(
            workspace, "order-adapters", "configuration"));
        final ApplicationFiles.Content model = read.execute(new ReadApplicationFileUseCase.ReadFileQuery(
            workspace, "order-adapters", "model.json"));

        assertThat(listed.files()).extracting(ApplicationFiles.File::kind).startsWith(
            ApplicationFiles.Kind.CONFIGURATION, ApplicationFiles.Kind.WORKSPACE);
        assertThat(listed.files()).extracting(ApplicationFiles.File::name).contains("model.json");
        assertThat(configuration.content()).isEqualTo(Files.readString(PROJECT.resolve("dddlens.yaml"),
            StandardCharsets.UTF_8));
        assertThat(model.content()).startsWith("{");
        assertThatThrownBy(() -> read.execute(new ReadApplicationFileUseCase.ReadFileQuery(workspace,
            "order-adapters", "../../pom.xml"))).isInstanceOf(DddlensException.class)
            .hasMessageContaining("No file");
    }

    @Test
    @Order(9)
    @DisplayName("documents a state from before the configuration existed with the current configuration")
    void shouldTakeTheCurrentConfigurationForAnOlderState() throws Exception {
        final String branch = git(PROJECT, "rev-parse", "--abbrev-ref", "HEAD").strip();
        git(PROJECT, "checkout", "--quiet", "-b", "ohne-konfiguration", mainCommit);
        git(PROJECT, "rm", "--quiet", "dddlens.yaml");
        git(PROJECT, "commit", "--quiet", "-m", "no configuration yet");
        git(PROJECT, "checkout", "--quiet", branch);
        final Path workspace = workspace("old", null);

        final CodeStatesDiff diff = compare(workspace, "ohne-konfiguration", "main");

        assertThat(diff.from().output()).isDirectory();
        assertThat(diff.diff()).isNotNull();
        assertThat(git(PROJECT, "status", "--porcelain")).as("project directory unchanged").isBlank();
    }

    private static CodeStatesDiff compare(final Path workspace, final String from, final String to) {
        return new DddlensRunner().compareCodeStates().execute(new CompareCodeStatesCommand(workspace,
            "order-adapters", from, to, new RunOptions(true, false, null, null, SourceSelection.SOURCES, null, true),
            Set.of(), new DiffOutput(workspace.getParent().resolve("diff"), false, "en", 0), null));
    }

    private static ApplicationResult run(final Path workspace, final boolean current) {
        return new DddlensRunner().runWorkspace().execute(new RunWorkspaceCommand(workspace, null,
            new RunOptions(true, false, null, null, null, null, true, current), null)).applications().getFirst();
    }

    /** A workspace next to the project with the copies in a folder of its own, optionally with a fixed commit. */
    private static Path workspace(final String name, final String commit) throws IOException {
        final Path file = WORK.resolve(name).resolve("dddlens-workspace.yaml");
        Files.createDirectories(file.getParent());
        Files.writeString(file, """
            version: 1
            checkouts: ../copies
            applications:
              - name: order-adapters
                directory: %s
                source: sources
                config: %s
            """.formatted(slashes(PROJECT), slashes(PROJECT.resolve("dddlens.yaml")))
            + (commit == null ? "" : "    commit: " + commit + "\n"), StandardCharsets.UTF_8);
        return file;
    }

    private static String slashes(final Path path) {
        return path.toString().replace('\\', '/');
    }

    private static String git(final Path directory, final String... arguments) throws Exception {
        final List<String> command = new ArrayList<>(List.of("git"));
        command.addAll(List.of(arguments));
        final Process process = new ProcessBuilder(command).directory(directory.toFile()).redirectErrorStream(true)
            .start();
        final String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(process.waitFor(1, TimeUnit.MINUTES)).isTrue();
        assertThat(process.exitValue()).as(String.join(" ", arguments) + ": " + output).isZero();
        return output;
    }

    private static void copy(final Path from, final Path to) throws IOException {
        try (Stream<Path> files = Files.walk(from)) {
            for (final Path file : files.filter(Files::isRegularFile).toList()) {
                final Path target = to.resolve(from.relativize(file).toString());
                Files.createDirectories(target.getParent());
                Files.copy(file, target);
            }
        }
    }
}
