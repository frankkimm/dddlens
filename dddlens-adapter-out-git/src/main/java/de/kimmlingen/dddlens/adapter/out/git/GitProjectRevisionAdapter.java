package de.kimmlingen.dddlens.adapter.out.git;

import de.kimmlingen.dddlens.adapter.out.git.GitCommands.Result;
import de.kimmlingen.dddlens.application.workspace.port.out.ProjectRevisionPort;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Reads the commit of a project folder with the installed git; only a folder that is the root of its repository
 * counts, so that a project inside a larger repository, e.g. an example, has no revision.
 */
public class GitProjectRevisionAdapter implements ProjectRevisionPort {

    private final GitCommands git;

    /**
     * Creates the adapter with {@code git} from the path.
     */
    public GitProjectRevisionAdapter() {
        this.git = new GitCommands("git");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<Revision> revision(final Path directory) {
        try {
            if (!Files.isDirectory(directory)) {
                return Optional.empty();
            }
            final Result top = git.run(directory, "rev-parse", "--show-toplevel");
            if (top.exitCode() != 0 || !Files.isSameFile(Path.of(top.output().strip()), directory)) {
                return Optional.empty();
            }
            final Result head = git.run(directory, "rev-parse", "HEAD");
            if (head.exitCode() != 0) {
                return Optional.empty();
            }
            final Result status = git.run(directory, "status", "--porcelain", "--untracked-files=no");
            final Result remote = git.run(directory, "remote", "get-url", "origin");
            return Optional.of(new Revision(head.output().strip(), status.exitCode() == 0
                && !status.output().isBlank(), remote.exitCode() == 0 && !remote.output().isBlank()
                    ? remote.output().strip() : null));
        } catch (final IOException | RuntimeException e) {
            // no git, no repository: no revision
            return Optional.empty();
        }
    }
}
