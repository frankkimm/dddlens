package de.kimmlingen.dddlens.adapter.out.git;

import de.kimmlingen.dddlens.application.comparison.model.CodeStates;
import de.kimmlingen.dddlens.application.comparison.model.CodeStates.CodeState;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Tag("integration")
@DisplayName("GitRepositoryStatesAdapter")
class GitRepositoryStatesAdapterTest {

    private final GitRepositoryStatesAdapter adapter = new GitRepositoryStatesAdapter();

    private final GitCommands git = new GitCommands("git");

    /** Removed by {@link #removeTemp()}: Git writes its objects read-only. */
    @TempDir(cleanup = CleanupMode.NEVER)
    private Path temp;

    private Path repository;

    private String first;

    private String feature;

    private String merge;

    @AfterEach
    void removeTemp() {
        TestFolders.deleteQuietly(temp);
    }

    @BeforeEach
    void createRepository() throws IOException {
        Assumptions.assumeTrue(git.run(temp, "--version").successful(), "git is not installed");
        repository = temp.resolve("repo");
        Files.createDirectories(repository);
        run("init", "-q", "-b", "main");
        run("config", "user.email", "test@example.com");
        run("config", "user.name", "Test");
        run("config", "commit.gpgsign", "false");
        run("config", "tag.gpgsign", "false");
        write("a.txt", "one");
        run("add", "-A");
        run("commit", "-q", "-m", "Erster Stand");
        first = head();
        run("tag", "v1");
        run("checkout", "-q", "-b", "feature/rollen");
        write("b.txt", "two");
        run("add", "-A");
        run("commit", "-q", "-m", "Neue Rollen");
        feature = head();
        run("checkout", "-q", "main");
        run("merge", "-q", "--no-ff", "-m", "Merge pull request #80", "-m", "Neue Rollen für Command- und Query-API",
            "feature/rollen");
        merge = head();
        run("tag", "-a", "v2", "-m", "Zweite Version");
        run("update-ref", "refs/remotes/origin/nur-entfernt", first);
        run("symbolic-ref", "refs/remotes/origin/HEAD", "refs/remotes/origin/nur-entfernt");
    }

    @Test
    @DisplayName("lists the checked out branch, its last commits, branches and tags")
    void shouldListTheStates() {
        final CodeStates states = adapter.states(repository, 10, 10);

        assertThat(states.branch()).isEqualTo("main");
        assertThat(states.head().commit()).isEqualTo(merge);
        assertThat(states.commits()).extracting(CodeState::commit).containsExactly(merge, first);
        assertThat(states.commits().getFirst().subject()).isEqualTo("Neue Rollen für Command- und Query-API");
        assertThat(states.commits().getFirst().name()).isEqualTo(merge.substring(0, 8));
        assertThat(states.commits().getFirst().time()).isNotNull();
        assertThat(states.commits().getLast().subject()).isEqualTo("Erster Stand");
        assertThat(states.branches()).extracting(CodeState::name)
            .containsExactlyInAnyOrder("main", "feature/rollen", "origin/nur-entfernt");
        assertThat(states.branches()).filteredOn(CodeState::remote).singleElement().satisfies(remote ->
            assertThat(remote.commit()).isEqualTo(first));
        assertThat(states.branches()).filteredOn(state -> state.name().equals("feature/rollen")).singleElement()
            .satisfies(branch -> assertThat(branch.commit()).isEqualTo(feature));
        assertThat(states.tags()).extracting(CodeState::name).containsExactlyInAnyOrder("v1", "v2");
        assertThat(states.tags()).filteredOn(tag -> tag.name().equals("v2")).singleElement().satisfies(tag -> {
            assertThat(tag.commit()).isEqualTo(merge);
            assertThat(tag.subject()).isEqualTo("Neue Rollen für Command- und Query-API");
        });
        assertThat(states.tags()).filteredOn(tag -> tag.name().equals("v1")).singleElement().satisfies(tag ->
            assertThat(tag.commit()).isEqualTo(first));
    }

    @Test
    @DisplayName("keeps to the limits and knows no branch at a commit without branch")
    void shouldKeepToTheLimitsAndKnowDetachedHead() {
        run("checkout", "-q", "--detach", first);

        final CodeStates states = adapter.states(repository, 1, 1);

        assertThat(states.branch()).isNull();
        assertThat(states.head().commit()).isEqualTo(first);
        assertThat(states.commits()).hasSize(1);
        assertThat(states.tags()).hasSize(1);
    }

    @Test
    @DisplayName("describes a commit and nothing for an unknown or malformed one")
    void shouldDescribeCommit() {
        assertThat(adapter.describe(repository, feature)).hasValueSatisfying(state -> {
            assertThat(state.subject()).isEqualTo("Neue Rollen");
            assertThat(state.name()).isEqualTo(feature.substring(0, 8));
        });
        assertThat(adapter.describe(repository, "0".repeat(40))).isEmpty();
        assertThat(adapter.describe(repository, "main")).isEmpty();
        assertThat(adapter.describe(repository, null)).isEmpty();
    }

    @Test
    @DisplayName("refuses a repository without commit")
    void shouldRefuseEmptyRepository() throws IOException {
        final Path empty = temp.resolve("empty");
        Files.createDirectories(empty);
        git.run(empty, "init", "-q");

        assertThatThrownBy(() -> adapter.states(empty, 5, 5)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("no commit");
    }

    private String head() {
        return run("rev-parse", "HEAD").strip();
    }

    private void write(final String file, final String content) throws IOException {
        Files.writeString(repository.resolve(file), content, StandardCharsets.UTF_8);
    }

    private String run(final String... arguments) {
        final GitCommands.Result result = git.run(repository, arguments);
        assertThat(result.successful()).as(String.join(" ", arguments) + ": " + result.errors()).isTrue();
        return result.output();
    }
}
