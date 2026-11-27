package de.kimmlingen.dddlens.adapter.out.git;

import de.kimmlingen.dddlens.application.error.DddlensException;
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
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Tag("integration")
@DisplayName("GitWorkspaceRepositoryAdapter")
class GitWorkspaceRepositoryAdapterTest {

    private static final String FILE = "docs/Ordner mit Ümlaut/model.json";

    private final GitWorkspaceRepositoryAdapter adapter = new GitWorkspaceRepositoryAdapter();

    private final GitCommands git = new GitCommands("git");

    /** Removed by {@link #removeTemp()}: Git writes its objects read-only. */
    @TempDir(cleanup = CleanupMode.NEVER)
    private Path temp;

    @AfterEach
    void removeTemp() {
        TestFolders.deleteQuietly(temp);
    }

    private Path repository;

    private String first;

    private String second;

    @BeforeEach
    void createRepository() throws IOException {
        Assumptions.assumeTrue(gitInstalled(), "git is not installed");
        repository = temp.resolve("repo");
        Files.createDirectories(repository.resolve("docs/Ordner mit Ümlaut"));
        run("init", "-q", "-b", "main");
        run("config", "user.email", "test@example.com");
        run("config", "user.name", "Test");
        run("config", "commit.gpgsign", "false");
        write(FILE, "{\"formatVersion\": 1}\n");
        run("add", "-A");
        run("commit", "-q", "-m", "one");
        run("tag", "v1");
        first = run("rev-parse", "HEAD").strip();
        write(FILE, "{\"formatVersion\": 1, \"language\": \"de\"}\n");
        run("commit", "-q", "-am", "two");
        second = run("rev-parse", "HEAD").strip();
        write(FILE, "uncommitted\n");
    }

    @Test
    @DisplayName("finds the working copy from a sub folder and nothing outside a repository")
    void shouldLocateRepository() {
        assertThat(adapter.locate(repository.resolve("docs/Ordner mit Ümlaut"))).hasValueSatisfying(root ->
            assertThat(root).isEqualTo(repository.toAbsolutePath().normalize()));
        assertThat(adapter.locate(repository)).contains(repository.toAbsolutePath().normalize());
        assertThat(adapter.locate(temp)).isEmpty();
        assertThat(adapter.locate(temp.resolve("missing"))).isEmpty();
        assertThat(adapter.stateFile(repository)).hasValueSatisfying(index ->
            assertThat(index.getFileName()).hasToString("index"));
        assertThat(adapter.stateFile(temp)).isEmpty();
    }

    @Test
    @DisplayName("resolves commit, branch, tag and relative states and rejects unknown ones")
    void shouldResolveStates() {
        assertThat(adapter.resolve(repository, "main")).isEqualTo(second);
        assertThat(adapter.resolve(repository, "HEAD~1")).isEqualTo(first);
        assertThat(adapter.resolve(repository, "v1")).isEqualTo(first);
        assertThat(adapter.resolve(repository, first.substring(0, 7))).isEqualTo(first);
        assertThatThrownBy(() -> adapter.resolve(repository, "nonsense"))
            .isInstanceOfSatisfying(DddlensException.class, e -> assertThat(e.code())
                .isEqualTo(DddlensException.INVALID_INPUT)).hasMessageContaining("nonsense");
        assertThatThrownBy(() -> adapter.resolve(repository, "--all")).hasMessageContaining("Invalid state");
        assertThatThrownBy(() -> adapter.resolve(repository, " ")).isInstanceOf(DddlensException.class);
    }

    @Test
    @DisplayName("reads files of a commit, also with blanks and umlauts in the path, and nothing for missing ones")
    void shouldReadFilesOfCommits() {
        assertThat(adapter.fileAt(repository, first, FILE)).contains("{\"formatVersion\": 1}\n");
        assertThat(adapter.fileAt(repository, second, FILE)).hasValueSatisfying(content ->
            assertThat(content).contains("\"de\""));
        assertThat(adapter.fileAt(repository, first, "docs/missing.json")).isEmpty();
        assertThatIllegalArgumentException().isThrownBy(() -> adapter.fileAt(repository, "main", FILE));
    }

    @Test
    @DisplayName("leaves working copy, index and branch unchanged")
    void shouldNotChangeRepository() {
        final String statusBefore = run("status", "--porcelain");
        final String headBefore = run("rev-parse", "HEAD");

        adapter.locate(repository);
        adapter.resolve(repository, "HEAD~1");
        adapter.fileAt(repository, first, FILE);

        assertThat(run("status", "--porcelain")).isEqualTo(statusBefore);
        assertThat(run("rev-parse", "HEAD")).isEqualTo(headBefore);
    }

    @Test
    @DisplayName("names a missing git program as invalid input")
    void shouldRejectMissingGit() {
        assertThatThrownBy(() -> new GitWorkspaceRepositoryAdapter("dddlens-no-such-git").locate(repository))
            .isInstanceOfSatisfying(DddlensException.class, e -> assertThat(e.code())
                .isEqualTo(DddlensException.INVALID_INPUT)).hasMessageContaining("is git installed");
    }

    private static boolean gitInstalled() {
        try {
            return new GitCommands("git").run(Path.of("."), "--version").successful();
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
        Files.writeString(repository.resolve(path), content, StandardCharsets.UTF_8);
    }
}
