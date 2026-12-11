package de.kimmlingen.dddlens.adapter.out.git;

import de.kimmlingen.dddlens.adapter.out.git.GitCommands.Result;
import de.kimmlingen.dddlens.application.wizard.port.out.RemoteRepositoryPort;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Optional;

/**
 * Asks a repository with {@code git ls-remote}; nothing is fetched.
 */
public class GitRemoteRepositoryAdapter implements RemoteRepositoryPort {

    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    private final GitCommands git;

    /**
     * Creates the adapter with {@code git} from the path.
     */
    public GitRemoteRepositoryAdapter() {
        this.git = new GitCommands("git");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<String> head(final String url) {
        return first(ls(url, "HEAD"));
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<State> resolve(final String url, final String ref) {
        if (ref == null || ref.isBlank()) {
            return Optional.empty();
        }
        final String name = ref.strip();
        if (first(ls(url, "refs/tags/" + name)).isPresent()) {
            return Optional.of(new State(null, name));
        }
        return first(ls(url, "refs/heads/" + name)).map(commit -> new State(commit, null));
    }

    private Optional<Result> ls(final String url, final String pattern) {
        try {
            final Result result = git.run(Path.of(System.getProperty("java.io.tmpdir")), TIMEOUT, "ls-remote",
                "--", url, pattern);
            return result.exitCode() == 0 ? Optional.of(result) : Optional.empty();
        } catch (final RuntimeException unreachable) {
            return Optional.empty();
        }
    }

    private static Optional<String> first(final Optional<Result> result) {
        return result.flatMap(answer -> answer.output().lines().map(line -> line.split("\\s+")[0])
            .filter(commit -> commit.matches("[0-9a-f]{40}|[0-9a-f]{64}")).findFirst());
    }
}
