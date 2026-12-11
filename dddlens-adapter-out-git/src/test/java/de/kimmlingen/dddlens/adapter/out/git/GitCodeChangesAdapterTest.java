package de.kimmlingen.dddlens.adapter.out.git;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.history.port.out.CodeChangesPort;
import de.kimmlingen.dddlens.application.history.port.out.HistoryPort;
import de.kimmlingen.dddlens.testsupport.TestFolders;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

@Tag("integration")
@DisplayName("GitCodeChangesAdapter")
class GitCodeChangesAdapterTest {

    private final GitCodeChangesAdapter adapter = new GitCodeChangesAdapter();

    private final GitCommands git = new GitCommands("git");

    /** Removed by {@link #removeTemp()}: Git writes its objects read-only. */
    @TempDir(cleanup = CleanupMode.NEVER)
    private Path temp;

    private Path repository;

    private String first;

    private String third;

    @AfterEach
    void removeTemp() {
        TestFolders.deleteQuietly(temp);
    }

    @BeforeEach
    void createRepository() throws IOException {
        Assumptions.assumeTrue(new GitCommands("git").run(Path.of("."), "--version").successful(),
            "git is not installed");
        repository = temp.resolve("project");
        Files.createDirectories(repository.resolve("src"));
        run("init", "-q", "-b", "main");
        run("config", "user.email", "test@example.com");
        run("config", "user.name", "Ann");
        run("config", "commit.gpgsign", "false");
        write("src/Order.java", "class Order {\n}\n");
        write("logo.bin", "\u0000\u0001");
        run("add", "-A");
        run("commit", "-q", "-m", "first");
        first = run("rev-parse", "HEAD").strip();
        write("src/Order.java", "class Order {\n    int amount;\n}\n");
        run("commit", "-q", "-am", "amount");
        write("src/Line.java", "class Line {\n}\n");
        Files.write(repository.resolve("logo.bin"), new byte[] {0, 2, 3});
        run("add", "-A");
        run("commit", "-q", "-m", "lines");
        third = run("rev-parse", "HEAD").strip();
    }

    @Test
    @DisplayName("lists the commits in between newest first and the files changed in total")
    void shouldListCommitsAndFiles() {
        final CodeChangesPort.Changes changes = adapter.between(repository, first, third, 10);

        assertThat(changes.commits()).extracting(HistoryPort.Commit::subject, HistoryPort.Commit::author)
            .containsExactly(tuple("lines", "Ann"), tuple("amount", "Ann"));
        assertThat(changes.more()).isFalse();
        assertThat(changes.files()).extracting(CodeChangesPort.FileChange::path, CodeChangesPort.FileChange::added,
            CodeChangesPort.FileChange::removed).containsExactly(tuple("logo.bin", null, null),
                tuple("src/Line.java", 2, 0), tuple("src/Order.java", 1, 0));
    }

    @Test
    @DisplayName("leaves out older commits beyond the limit and says so")
    void shouldLimitTheCommits() {
        final CodeChangesPort.Changes changes = adapter.between(repository, first, third, 1);

        assertThat(changes.commits()).extracting(HistoryPort.Commit::subject).containsExactly("lines");
        assertThat(changes.more()).isTrue();
    }

    @Test
    @DisplayName("rejects a commit that is not in the repository and anything that is no commit id")
    void shouldRejectUnknownCommits() {
        assertThatThrownBy(() -> adapter.between(repository, "a".repeat(40), third, 10))
            .isInstanceOf(DddlensException.class)
            .satisfies(e -> assertThat(((DddlensException) e).code()).isEqualTo(DddlensException.UNKNOWN_REFERENCE));
        assertThatThrownBy(() -> adapter.between(repository, "--all", third, 10))
            .isInstanceOf(DddlensException.class);
        assertThatThrownBy(() -> adapter.between(repository, null, third, 10)).isInstanceOf(DddlensException.class);
    }

    private String run(final String... arguments) {
        final GitCommands.Result result = git.run(repository, arguments);
        assertThat(result.successful()).as(String.join(" ", arguments) + ": " + result.errors()).isTrue();
        return result.output();
    }

    private void write(final String path, final String content) throws IOException {
        Files.writeString(repository.resolve(path), content, StandardCharsets.UTF_8);
    }
}
