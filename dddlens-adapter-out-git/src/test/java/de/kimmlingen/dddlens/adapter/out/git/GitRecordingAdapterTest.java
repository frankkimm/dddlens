package de.kimmlingen.dddlens.adapter.out.git;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.recording.RepositoryState;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Recording in a Git repository")
class GitRecordingAdapterTest {

    private final GitCommands git = new GitCommands("git");
    private final GitRecordingAdapter adapter = new GitRecordingAdapter();

    @TempDir
    private Path temp;

    private Path repository;

    @BeforeEach
    void createRepository() throws IOException {
        Assumptions.assumeTrue(gitInstalled(), "git is not installed");
        repository = temp.resolve("repo");
        Files.createDirectories(repository.resolve("docs/order"));
        run("init", "-q", "-b", "main");
        run("config", "user.email", "test@example.com");
        run("config", "user.name", "Test");
        run("config", "commit.gpgsign", "false");
        write("docs/dddlens-workspace.yaml", "version: 1\n");
        write("docs/order/model.json", "{}\n");
        write("src/Main.java", "class Main {}\n");
        write("notes.txt", "notes\n");
        run("add", "-A");
        run("commit", "-q", "-m", "start");
    }

    @Test
    @DisplayName("knows branch, author and a clean state")
    void shouldReadTheState() {
        assertThat(adapter.state(repository)).isEqualTo(new RepositoryState(true, "main", null, true));
        assertThat(adapter.state(temp)).isEqualTo(RepositoryState.NONE);
    }

    @Test
    @DisplayName("commits exactly the changed files of the workspace and leaves other changes and the index as they are")
    void shouldCommitOnlyTheWorkspace() throws IOException {
        write("docs/order/model.json", "{\"types\": []}\n");
        write("docs/order/new.svg", "<svg/>\n");
        write("src/Main.java", "class Main { }\n");
        write("notes.txt", "staged\n");
        run("add", "notes.txt");

        final List<String> changes = adapter.changes(repository, List.of(repository.resolve("docs"),
            repository.resolve("missing")));
        assertThat(changes).containsExactly("docs/order/model.json", "docs/order/new.svg");

        final String commit = adapter.commit(repository, changes, "dddlens: order @ 1.0");

        assertThat(commit).hasSize(40).isEqualTo(run("rev-parse", "HEAD").strip());
        assertThat(run("show", "--name-only", "--format=%s", "HEAD").strip().lines())
            .containsExactly("dddlens: order @ 1.0", "", "docs/order/model.json", "docs/order/new.svg");
        assertThat(run("status", "--porcelain").lines()).containsExactlyInAnyOrder(" M src/Main.java",
            "M  notes.txt");
        assertThat(adapter.changes(repository, List.of(Path.of("docs")))).isEmpty();
    }

    @Test
    @DisplayName("reports a rejecting hook and makes no commit")
    void shouldReportARejectingHook() throws IOException {
        final Path hook = repository.resolve(".git/hooks/pre-commit");
        Files.writeString(hook, "#!/bin/sh\necho 'no commits today' >&2\nexit 1\n", StandardCharsets.UTF_8);
        hook.toFile().setExecutable(true);
        write("docs/order/model.json", "{\"types\": []}\n");
        final String before = run("rev-parse", "HEAD").strip();

        assertThatThrownBy(() -> adapter.commit(repository, List.of("docs/order/model.json"), "dddlens: order"))
            .isInstanceOfSatisfying(DddlensException.class,
                e -> assertThat(e.getMessage()).contains("no commits today"));
        assertThat(run("rev-parse", "HEAD").strip()).isEqualTo(before);
    }

    @Test
    @DisplayName("sees a merge in progress and a missing author")
    void shouldSeeAMergeAndAMissingAuthor() throws IOException {
        Files.writeString(repository.resolve(".git/MERGE_HEAD"), run("rev-parse", "HEAD"), StandardCharsets.UTF_8);
        assertThat(adapter.state(repository).operation()).isEqualTo("MERGE");

        Files.delete(repository.resolve(".git/MERGE_HEAD"));
        run("config", "user.email", "");
        assertThat(adapter.state(repository).identity()).isFalse();
    }

    private boolean gitInstalled() {
        try {
            return git.run(Path.of("."), "--version").successful();
        } catch (final DddlensException e) {
            return false;
        }
    }

    private String run(final String... arguments) {
        final GitCommands.Result result = git.run(repository, arguments);
        assertThat(result.successful()).as(String.join(" ", arguments) + ": " + result.errors()).isTrue();
        return result.output();
    }

    private void write(final String path, final String content) throws IOException {
        final Path file = repository.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }
}
