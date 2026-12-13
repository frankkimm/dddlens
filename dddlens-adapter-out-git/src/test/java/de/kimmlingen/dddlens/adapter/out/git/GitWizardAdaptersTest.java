package de.kimmlingen.dddlens.adapter.out.git;

import de.kimmlingen.dddlens.application.history.port.out.HistoryPort;
import de.kimmlingen.dddlens.application.wizard.port.out.RemoteRepositoryPort;
import de.kimmlingen.dddlens.application.workspace.port.out.ProjectRevisionPort;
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

@DisplayName("Git für Wizard, Historie und Projektstand")
class GitWizardAdaptersTest {

    private final GitCommands git = new GitCommands("git");

    @TempDir
    private Path temp;

    private Path repository;

    @BeforeEach
    void createRepository() throws IOException {
        Assumptions.assumeTrue(git.run(temp, "--version").exitCode() == 0, "git is not installed");
        repository = temp.resolve("project");
        Files.createDirectories(repository.resolve("module"));
        run(repository, "init", "-q", "-b", "main");
        run(repository, "config", "user.email", "test@example.com");
        run(repository, "config", "user.name", "Test");
        run(repository, "config", "commit.gpgsign", "false");
        Files.writeString(repository.resolve("pom.xml"), "<project/>\n", StandardCharsets.UTF_8);
        Files.writeString(repository.resolve(".gitignore"), "out/\n", StandardCharsets.UTF_8);
        run(repository, "add", "-A");
        run(repository, "commit", "-q", "-m", "start");
        run(repository, "tag", "v1.0");
    }

    @Test
    @DisplayName("fragt ein Repository nach seinem Stand, ohne es zu holen")
    void shouldAskARepositoryForItsStates() {
        final GitRemoteRepositoryAdapter remote = new GitRemoteRepositoryAdapter();
        final String url = repository.toUri().toString();
        final String head = head();

        assertThat(remote.head(url)).contains(head);
        assertThat(remote.resolve(url, "main")).contains(new RemoteRepositoryPort.State(head, null));
        assertThat(remote.resolve(url, "v1.0")).contains(new RemoteRepositoryPort.State(null, "v1.0"));
        assertThat(remote.resolve(url, "nowhere")).isEmpty();
        assertThat(remote.resolve(url, " ")).isEmpty();
        assertThat(remote.head(temp.resolve("missing").toUri().toString())).isEmpty();
    }

    @Test
    @DisplayName("liest den Stand eines Projektordners, der selbst ein Repository ist, und keinen eines Unterordners")
    void shouldReadTheRevisionOfAProject() throws IOException {
        final GitProjectRevisionAdapter revisions = new GitProjectRevisionAdapter();

        assertThat(revisions.revision(repository)).contains(new ProjectRevisionPort.Revision(head(), false));
        assertThat(revisions.revision(repository.resolve("module"))).isEmpty();
        assertThat(revisions.revision(temp.resolve("missing"))).isEmpty();
        assertThat(revisions.revision(temp)).isEmpty();

        Files.writeString(repository.resolve("pom.xml"), "<project><changed/></project>\n", StandardCharsets.UTF_8);
        assertThat(revisions.revision(repository)).contains(new ProjectRevisionPort.Revision(head(), true));

        run(repository, "remote", "add", "origin", "git@github.com:example/shop.git");
        assertThat(revisions.revision(repository)).contains(new ProjectRevisionPort.Revision(head(), true,
            "git@github.com:example/shop.git"));
    }

    @Test
    @DisplayName("listet die Commits eines Pfads seitenweise und erkennt ignorierte Ordner")
    void shouldListCommitsAndIgnoredFolders() throws IOException {
        final GitHistoryAdapter history = new GitHistoryAdapter();
        Files.writeString(repository.resolve("module/model.json"), "{}\n", StandardCharsets.UTF_8);
        run(repository, "add", "-A");
        run(repository, "commit", "-q", "-m", "first export");
        Files.writeString(repository.resolve("module/model.json"), "{\"a\": 1}\n", StandardCharsets.UTF_8);
        run(repository, "commit", "-q", "-am", "second export");

        final List<HistoryPort.Commit> commits = history.log(repository, List.of("module/model.json"), 10, 0);

        assertThat(commits).extracting(HistoryPort.Commit::subject).containsExactly("second export", "first export");
        assertThat(commits.getFirst().author()).isEqualTo("Test");
        assertThat(history.log(repository, List.of("module/model.json"), 1, 1)).extracting(HistoryPort.Commit::subject)
            .containsExactly("first export");
        assertThat(history.ignored(repository, "out/order")).isTrue();
        assertThat(history.ignored(repository, "module")).isFalse();
        final Path empty = temp.resolve("empty");
        Files.createDirectories(empty);
        run(empty, "init", "-q", "-b", "main");
        assertThat(history.log(empty, List.of("model.json"), 10, 0)).isEmpty();
    }

    @Test
    @DisplayName("legt auf Wunsch ein leeres Repository an")
    void shouldCreateARepository() throws IOException {
        final Path folder = temp.resolve("documentation");
        Files.createDirectories(folder);

        new GitRecordingAdapter().init(folder);

        assertThat(folder.resolve(".git")).isDirectory();
    }

    private String head() {
        return git.run(repository, "rev-parse", "HEAD").output().strip();
    }

    private void run(final Path directory, final String... arguments) {
        final GitCommands.Result result = git.run(directory, arguments);
        assertThat(result.exitCode()).as(String.join(" ", arguments) + ": " + result.errors()).isZero();
    }
}
