package de.kimmlingen.dddlens.adapter.out.git;

import de.kimmlingen.dddlens.adapter.out.git.GitCommands.Result;
import de.kimmlingen.dddlens.application.comparison.port.out.WorkspaceRepositoryPort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Reads states of a git repository with the installed git: finds the working copy, resolves commits, branches and
 * tags, and reads files of a commit. It runs only reading commands ({@code rev-parse}, {@code cat-file}); working
 * copy, index and branch stay as they are.
 */
public class GitWorkspaceRepositoryAdapter implements WorkspaceRepositoryPort {

    private static final Pattern COMMIT = Pattern.compile("[0-9a-f]{40,64}");

    private final GitCommands git;

    /**
     * Creates the adapter for the git on the search path.
     */
    public GitWorkspaceRepositoryAdapter() {
        this("git");
    }

    /**
     * Creates the adapter for another git program, e.g. in tests.
     *
     * @param executable name or path of the git program
     */
    public GitWorkspaceRepositoryAdapter(final String executable) {
        this.git = new GitCommands(executable);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<Path> locate(final Path directory) {
        final Path absolute = directory.toAbsolutePath().normalize();
        if (!Files.isDirectory(absolute)) {
            return Optional.empty();
        }
        final Result result = git.run(absolute, "rev-parse", "--show-cdup");
        if (!result.successful()) {
            return Optional.empty();
        }
        final String up = result.output().strip();
        return Optional.of(up.isEmpty() ? absolute : absolute.resolve(up).normalize());
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public String resolve(final Path repository, final String ref) {
        if (ref == null || ref.isBlank() || ref.startsWith("-")) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "Invalid state '" + ref + "'");
        }
        final Result result = git.run(repository, "rev-parse", "--verify", "--quiet", "--end-of-options",
            ref + "^{commit}");
        final String commit = result.output().strip();
        if (!result.successful() || !COMMIT.matcher(commit).matches()) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "Unknown state '" + ref + "' in " + repository);
        }
        return commit;
    }

    /**
     * {@inheritDoc}. For git the index: commits, checkouts and resets write it.
     */
    @Override
    public Optional<Path> stateFile(final Path repository) {
        final Result result = git.run(repository, "rev-parse", "--absolute-git-dir");
        return result.successful() && !result.output().isBlank()
            ? Optional.of(Path.of(result.output().strip()).resolve("index")) : Optional.empty();
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<String> fileAt(final Path repository, final String commit, final String path) {
        if (commit == null || !COMMIT.matcher(commit).matches()) {
            throw new IllegalArgumentException("not a full commit id: " + commit);
        }
        final Result result = git.run(repository, "cat-file", "blob", commit + ":" + path);
        return result.successful() ? Optional.of(result.output()) : Optional.empty();
    }
}
