package de.kimmlingen.dddlens.adapter.out.git;

import de.kimmlingen.dddlens.adapter.out.git.GitCommands.Result;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.history.port.out.HistoryPort;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads the history with {@code git log} on the current branch.
 */
public class GitHistoryAdapter implements HistoryPort {

    private static final String SEPARATOR = "\u001f";

    private final GitCommands git;

    /**
     * Creates the adapter with {@code git} from the path.
     */
    public GitHistoryAdapter() {
        this.git = new GitCommands("git");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<Commit> log(final Path repository, final List<String> paths, final int limit, final int skip) {
        final List<String> arguments = new ArrayList<>(List.of("log", "--max-count=" + limit, "--skip=" + skip,
            "--format=%H" + SEPARATOR + "%ct" + SEPARATOR + "%an" + SEPARATOR + "%s", "--"));
        arguments.addAll(paths);
        final Result result = git.run(repository, arguments.toArray(String[]::new));
        if (result.exitCode() != 0) {
            // a repository without commits has no history
            if (result.errors().contains("does not have any commits")) {
                return List.of();
            }
            throw new DddlensException(DddlensException.INVALID_INPUT, "git log failed: " + result.errors());
        }
        final List<Commit> commits = new ArrayList<>();
        for (final String line : result.output().split("\n")) {
            final String[] parts = line.split(SEPARATOR, 4);
            if (parts.length == 4) {
                commits.add(new Commit(parts[0], Instant.ofEpochSecond(Long.parseLong(parts[1])), parts[2],
                    parts[3]));
            }
        }
        return commits;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public boolean ignored(final Path repository, final String path) {
        // exit code 0: ignored, 1: not ignored
        return git.run(repository, "check-ignore", "-q", "--", path).exitCode() == 0;
    }
}
