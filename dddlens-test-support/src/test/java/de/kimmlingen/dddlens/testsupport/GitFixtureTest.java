package de.kimmlingen.dddlens.testsupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("GitFixture")
class GitFixtureTest {

    @TempDir
    private Path temp;

    @Test
    @DisplayName("builds a repository with one branch per folder and the tags of tags.txt")
    void shouldBuildBranchesAndTags() throws Exception {
        final Path source = temp.resolve("source/shop-deploy");
        Files.createDirectories(source.resolve("main/apps"));
        Files.writeString(source.resolve("main/apps/order.yaml"), "kind: Application\n");
        Files.createDirectories(source.resolve("test"));
        Files.writeString(source.resolve("test/values.yaml"), "replicas: 2\n");
        Files.writeString(source.resolve("tags.txt"), "v1.0 main\n");

        final Map<String, Path> repositories = GitFixture.repositories(temp.resolve("source"), temp.resolve("git"));

        assertThat(repositories).containsOnlyKeys("shop-deploy");
        final Path repository = repositories.get("shop-deploy");
        assertThat(git(repository, "for-each-ref", "--format=%(refname)")).contains("refs/heads/main",
            "refs/heads/test", "refs/tags/v1.0");
        assertThat(git(repository, "show", "main:apps/order.yaml")).contains("kind: Application");
        assertThat(git(repository, "ls-tree", "-r", "--name-only", "test")).isEqualTo("values.yaml");
        assertThat(temp.resolve("git/shop-deploy.work")).doesNotExist();
    }

    @Test
    @DisplayName("refuses a source without a branch")
    void shouldRefuseWithoutBranch() throws IOException {
        final Path source = Files.createDirectories(temp.resolve("empty"));

        assertThatThrownBy(() -> GitFixture.repository(source, temp.resolve("git/empty")))
            .isInstanceOf(IllegalStateException.class).hasMessageContaining("no branch");
    }

    private static String git(final Path directory, final String... arguments) throws Exception {
        final String[] command = new String[arguments.length + 1];
        command[0] = "git";
        System.arraycopy(arguments, 0, command, 1, arguments.length);
        final Process process = new ProcessBuilder(command).directory(directory.toFile()).redirectErrorStream(true)
            .start();
        final String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        process.waitFor(30, TimeUnit.SECONDS);
        return output;
    }
}
