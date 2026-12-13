package de.kimmlingen.dddlens.adapter.out.git;

import de.kimmlingen.dddlens.application.deployment.model.FetchedState;
import de.kimmlingen.dddlens.testsupport.GitFixture;
import de.kimmlingen.dddlens.testsupport.TestFolders;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Fetches branches, tags and commits of a repository created in the test, so that no network is needed.
 */
@DisplayName("States of deliveries from branches")
class GitRefCheckoutTest {

    private static final Duration TIMEOUT = Duration.ofMinutes(1);

    private final GitCheckoutAdapter adapter = new GitCheckoutAdapter();

    /** Removed by {@link #removeDir()}: Git writes its objects read-only. */
    @TempDir(cleanup = CleanupMode.NEVER)
    private Path dir;

    @AfterEach
    void removeDir() {
        TestFolders.deleteQuietly(dir);
    }

    private String repository() throws IOException {
        final Path source = dir.resolve("source");
        Files.createDirectories(source.resolve("main"));
        Files.createDirectories(source.resolve("test"));
        Files.writeString(source.resolve("main/state.txt"), "main", StandardCharsets.UTF_8);
        Files.writeString(source.resolve("test/state.txt"), "test", StandardCharsets.UTF_8);
        Files.writeString(source.resolve("tags.txt"), "v1.0 test\n", StandardCharsets.UTF_8);
        return GitFixture.repository(source, dir.resolve("remote/deploy.git")).toString();
    }

    @Test
    @DisplayName("fetches two branches of one repository into copies of their own and resolves their commits")
    void shouldFetchBranchesSideBySide() throws IOException {
        final String repository = repository();
        final Path checkouts = dir.resolve("checkouts");

        final FetchedState main = adapter.checkoutRef(repository, "main", checkouts, true, TIMEOUT);
        final FetchedState test = adapter.checkoutRef(repository, "test", checkouts, true, TIMEOUT);

        assertThat(main.status()).isEqualTo(FetchedState.Status.FETCHED);
        assertThat(test.status()).isEqualTo(FetchedState.Status.FETCHED);
        assertThat(main.directory()).isNotEqualTo(test.directory());
        assertThat(main.directory().getFileName().toString()).endsWith("@main");
        assertThat(Files.readString(main.directory().resolve("state.txt"))).isEqualTo("main");
        assertThat(Files.readString(test.directory().resolve("state.txt"))).isEqualTo("test");
        assertThat(main.commit()).hasSize(40).isNotEqualTo(test.commit());

        final FetchedState again = adapter.checkoutRef(repository, "main", checkouts, true, TIMEOUT);
        assertThat(again.status()).isEqualTo(FetchedState.Status.REUSED);
        assertThat(again.commit()).isEqualTo(main.commit());
    }

    @Test
    @DisplayName("fetches the state a repository has checked out with HEAD")
    void shouldFetchHead() throws IOException {
        final String repository = repository();
        final Path checkouts = dir.resolve("checkouts");

        final FetchedState main = adapter.checkoutRef(repository, "main", checkouts, true, TIMEOUT);
        final FetchedState head = adapter.checkoutRef(repository, "HEAD", checkouts, true, TIMEOUT);

        assertThat(head.status()).isEqualTo(FetchedState.Status.FETCHED);
        assertThat(head.commit()).isEqualTo(main.commit());
        assertThat(Files.readString(head.directory().resolve("state.txt"))).isEqualTo("main");
        assertThat(adapter.checkoutRef(dir.resolve("missing").toString(), "HEAD", checkouts, true, TIMEOUT)
            .status()).isEqualTo(FetchedState.Status.FAILED);
    }

    @Test
    @DisplayName("fetches tags and commits and reuses a copy without fetching")
    void shouldFetchTagsAndCommits() throws IOException {
        final String repository = repository();
        final Path checkouts = dir.resolve("checkouts");

        final FetchedState tag = adapter.checkoutRef(repository, "v1.0", checkouts, true, TIMEOUT);
        final FetchedState commit = adapter.checkoutRef(repository, tag.commit(), checkouts, true, TIMEOUT);
        final FetchedState offline = adapter.checkoutRef(repository, "v1.0", checkouts, false, TIMEOUT);

        assertThat(Files.readString(tag.directory().resolve("state.txt"))).isEqualTo("test");
        assertThat(commit.available()).isTrue();
        assertThat(commit.commit()).isEqualTo(tag.commit());
        assertThat(commit.directory().getFileName().toString()).endsWith("@" + tag.commit().substring(0, 12));
        assertThat(offline.status()).isEqualTo(FetchedState.Status.REUSED);
    }

    @Test
    @DisplayName("reports a missing branch, a missing copy without fetching and an unreachable repository")
    void shouldReportWithoutException() throws IOException {
        final String repository = repository();
        final Path checkouts = dir.resolve("checkouts");

        assertThat(adapter.checkoutRef(repository, "nope", checkouts, true, TIMEOUT).status())
            .isEqualTo(FetchedState.Status.UNKNOWN_REF);
        assertThat(adapter.checkoutRef(repository, "main", checkouts, false, TIMEOUT)).satisfies(state -> {
            assertThat(state.status()).isEqualTo(FetchedState.Status.FAILED);
            assertThat(state.message()).contains("fetching is switched off");
        });
        assertThat(adapter.checkoutRef(dir.resolve("missing").toString(), "main", checkouts, true, TIMEOUT)
            .status()).isEqualTo(FetchedState.Status.FAILED);
    }

    @Test
    @DisplayName("places copies below host and path of the address, local repositories below local")
    void shouldNameFolders() {
        assertThat(GitRefCheckout.folder("https://user@git.example.com:8443/shop/deploy.git", "release/1.0"))
            .isEqualTo(Path.of("git.example.com/shop/deploy@release_1.0"));
        assertThat(GitRefCheckout.folder("git@git.example.com:shop/deploy.git", "main"))
            .isEqualTo(Path.of("git.example.com/shop/deploy@main"));
        assertThat(GitRefCheckout.folder("C:\\work\\deploy", "main").toString()).startsWith("local")
            .contains("deploy-").endsWith("@main");
    }
}
