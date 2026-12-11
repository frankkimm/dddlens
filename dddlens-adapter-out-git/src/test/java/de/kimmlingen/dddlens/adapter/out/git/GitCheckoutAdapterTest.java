package de.kimmlingen.dddlens.adapter.out.git;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.workspace.model.CheckedOutRepository;
import de.kimmlingen.dddlens.domain.workspace.RepositorySource;
import de.kimmlingen.dddlens.testsupport.TestFolders;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Fetches from a repository created in the test and reached as {@code file://}, so that no network is needed.
 */
@DisplayName("GitCheckoutAdapter")
class GitCheckoutAdapterTest {

    private static final Duration TIMEOUT = Duration.ofMinutes(1);

    private final GitCheckoutAdapter adapter = new GitCheckoutAdapter();

    private final GitCommands git = new GitCommands("git");

    /** Removed by {@link #removeDir()}: Git writes its objects read-only. */
    @TempDir(cleanup = CleanupMode.NEVER)
    private Path dir;

    @AfterEach
    void removeDir() {
        TestFolders.deleteQuietly(dir);
    }

    private Path checkouts;

    private String url;

    private String first;

    private String second;

    @BeforeEach
    void createRepository() throws IOException {
        final Path origin = Files.createDirectories(dir.resolve("origin/shop"));
        run(origin, "init", "--quiet");
        run(origin, "config", "user.email", "test@example.com");
        run(origin, "config", "user.name", "Test");
        run(origin, "config", "uploadpack.allowAnySHA1InWant", "true");
        Files.writeString(origin.resolve("pom.xml"), "<project/>", StandardCharsets.UTF_8);
        run(origin, "add", "pom.xml");
        run(origin, "commit", "--quiet", "-m", "first");
        first = run(origin, "rev-parse", "HEAD").strip();
        run(origin, "tag", "v1");
        Files.writeString(origin.resolve("README.md"), "second", StandardCharsets.UTF_8);
        run(origin, "add", "README.md");
        run(origin, "commit", "--quiet", "-m", "second");
        second = run(origin, "rev-parse", "HEAD").strip();
        url = origin.toUri().toString();
        checkouts = dir.resolve("copies");
    }

    @Test
    @DisplayName("fetches a commit into the folder for copies and reuses the copy without fetching")
    void shouldFetchAndReuse() {
        final RepositorySource source = new RepositorySource(url, first, null);

        final CheckedOutRepository fetched = adapter.checkout(source, checkouts, true, TIMEOUT);
        final CheckedOutRepository reused = adapter.checkout(source, checkouts, false, TIMEOUT);

        assertThat(fetched.directory()).isEqualTo(checkouts.resolve(source.checkoutPath()).toAbsolutePath()
            .normalize());
        assertThat(fetched.commit()).isEqualTo(first);
        assertThat(fetched.fetched()).isTrue();
        assertThat(fetched.directory().resolve("pom.xml")).exists();
        assertThat(fetched.directory().resolve("README.md")).doesNotExist();
        assertThat(reused.fetched()).isFalse();
        assertThat(reused.commit()).isEqualTo(first);
    }

    @Test
    @DisplayName("moves an existing copy to another commit and to a tag")
    void shouldMoveCopy() {
        adapter.checkout(new RepositorySource(url, first, null), checkouts, true, TIMEOUT);

        final CheckedOutRepository moved = adapter.checkout(new RepositorySource(url, second, null), checkouts, true,
            TIMEOUT);
        assertThat(moved.commit()).isEqualTo(second);
        assertThat(moved.directory().resolve("README.md")).exists();

        final CheckedOutRepository tagged = adapter.checkout(new RepositorySource(url, null, "v1"), checkouts, true,
            TIMEOUT);
        assertThat(tagged.commit()).isEqualTo(first);
        assertThat(tagged.directory().resolve("README.md")).doesNotExist();
    }

    @Test
    @DisplayName("leaves a copy with local changes as it is")
    void shouldKeepLocalChanges() throws IOException {
        final CheckedOutRepository copy = adapter.checkout(new RepositorySource(url, first, null), checkouts, true,
            TIMEOUT);
        Files.writeString(copy.directory().resolve("pom.xml"), "<project>changed</project>", StandardCharsets.UTF_8);

        assertThatThrownBy(() -> adapter.checkout(new RepositorySource(url, second, null), checkouts, true, TIMEOUT))
            .isInstanceOf(DddlensException.class).hasMessageContaining(DddlensException.CHECKOUT_MODIFIED)
            .hasMessageContaining("local changes");
        assertThat(copy.directory().resolve("pom.xml")).hasContent("<project>changed</project>");
    }

    @Test
    @DisplayName("fails for an unknown commit, a missing copy without fetching and an unreachable address")
    void shouldFailToFetch() {
        final String unknown = "0".repeat(40);

        assertThatThrownBy(() -> adapter.checkout(new RepositorySource(url, unknown, null), checkouts, true, TIMEOUT))
            .isInstanceOf(DddlensException.class).hasMessageContaining(DddlensException.FETCH_FAILED);
        assertThatThrownBy(() -> adapter.checkout(new RepositorySource(url + "-other", first, null), checkouts,
            false, TIMEOUT)).hasMessageContaining("fetching is switched off");
        assertThatThrownBy(() -> adapter.checkout(new RepositorySource(dir.resolve("absent").toUri().toString(),
            first, null), checkouts, true, TIMEOUT)).hasMessageContaining(DddlensException.FETCH_FAILED);
    }

    @Test
    @DisplayName("refuses a copy of another address and a folder that is no git copy")
    void shouldRefuseForeignFolders() throws IOException {
        final RepositorySource source = new RepositorySource(url, first, null);
        final CheckedOutRepository copy = adapter.checkout(source, checkouts, true, TIMEOUT);
        run(copy.directory(), "remote", "set-url", "origin", "https://example.org/other.git");

        assertThatThrownBy(() -> adapter.checkout(source, checkouts, true, TIMEOUT))
            .hasMessageContaining("belongs to https://example.org/other.git");

        final Path other = dir.resolve("other-copies");
        final Path folder = Files.createDirectories(other.resolve(source.checkoutPath()));
        Files.writeString(folder.resolve("note.txt"), "x", StandardCharsets.UTF_8);
        assertThatThrownBy(() -> adapter.checkout(source, other, true, TIMEOUT)).hasMessageContaining("no git copy");
    }

    @Test
    @DisplayName("fails with its own code when git cannot be started")
    void shouldFailWithoutGit() {
        assertThatThrownBy(() -> new GitCheckoutAdapter("no-such-git-program").checkout(
            new RepositorySource(url, first, null), checkouts, true, TIMEOUT))
            .isInstanceOf(DddlensException.class).hasMessageContaining(DddlensException.FETCH_FAILED)
            .hasMessageContaining("is git installed");
    }

    private String run(final Path directory, final String... arguments) {
        final GitCommands.Result result = git.run(directory, arguments);
        assertThat(result.successful()).as(String.join(" ", arguments) + ": " + result.errors()).isTrue();
        return result.output();
    }
}
