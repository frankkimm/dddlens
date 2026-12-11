package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.workspace.ApplicationResult;
import de.kimmlingen.dddlens.domain.workspace.RepositorySource;
import de.kimmlingen.dddlens.testsupport.TestFolders;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * dddlens fetches the repository named in a workspace file and documents it from its sources. The repository is a
 * copy of an example, made a git repository in the test and reached as {@code file://}, so that no network is
 * needed.
 */
@DisplayName("Fetching a repository of a workspace")
class RepositoryCheckoutAcceptanceTest {

    private static final Path EXAMPLES = Path.of(System.getProperty("examples.dir", "../dddlens-examples"));

    private static final Path WORK = Path.of("target/acceptance/repository").toAbsolutePath();

    /**
     * Git writes its objects read-only; on Windows a later {@code mvn clean} could not delete them. The files stay
     * for a look after the run, but writable.
     */
    @AfterAll
    static void makeWritable() {
        TestFolders.makeWritable(WORK);
    }

    @Test
    @DisplayName("fetches the commit, documents the copy, reuses it and names address and commit")
    void shouldFetchAndDocument() throws Exception {
        assertThat(TestFolders.deleteQuietly(WORK)).as("folder of an earlier run removed").isTrue();
        final Path origin = WORK.resolve("origin/order-adapters");
        copy(EXAMPLES.resolve("order-adapters/src"), origin.resolve("src"));
        Files.copy(EXAMPLES.resolve("order-adapters/pom.xml"), origin.resolve("pom.xml"));
        git(origin, "init", "--quiet");
        git(origin, "config", "user.email", "test@example.com");
        git(origin, "config", "user.name", "Test");
        git(origin, "config", "uploadpack.allowAnySHA1InWant", "true");
        git(origin, "add", ".");
        git(origin, "commit", "--quiet", "-m", "example");
        final String commit = git(origin, "rev-parse", "HEAD").strip();
        final String url = origin.toUri().toString();
        final Path workspace = WORK.resolve("workspace/dddlens-workspace.yaml");
        Files.createDirectories(workspace.getParent());
        Files.writeString(workspace, """
            version: 1
            checkouts: ../copies
            applications:
              - name: order-adapters
                repository:
                  url: %s
                  commit: %s
                config: %s
            """.formatted(url, commit, EXAMPLES.resolve("order-adapters/dddlens.yaml").toAbsolutePath().toString()
                .replace('\\', '/')), StandardCharsets.UTF_8);

        final ApplicationResult first = run(workspace, true);
        final ApplicationResult second = run(workspace, false);

        assertThat(first.failure()).as("first run").isNull();
        assertThat(second.failure()).as("second run without fetching").isNull();
        final String export = Files.readString(second.outputDirectory().resolve("model.json"), StandardCharsets.UTF_8);
        assertThat(export).contains("\"kind\": \"sources\"", "\"url\": \"" + url + "\"",
            "\"commit\": \"" + commit + "\"", "fk_order_line_order");
        assertThat(Files.readString(second.report(), StandardCharsets.UTF_8)).contains("- Repository: " + url);
        // the copy of a local repository lies below local/ under its last folder and a short hash
        final Path copy = WORK.resolve("copies").resolve(new RepositorySource(url, commit, null).checkoutPath());
        assertThat(copy.resolve(".git")).isDirectory();
        assertThat(copy.getFileName().toString()).startsWith("order-adapters-");
        assertThat(git(copy, "status", "--porcelain")).isBlank();
        assertThat(copy.resolve("target")).doesNotExist();
    }

    private static ApplicationResult run(final Path workspace, final boolean fetch) {
        return new DddlensRunner().runWorkspace().execute(new RunWorkspaceCommand(workspace, null,
            new RunOptions(false, false, null, null, null, null, fetch), null)).applications().getFirst();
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
