package de.kimmlingen.dddlens.adapter.out.git;

import de.kimmlingen.dddlens.adapter.out.git.GitCommands.Result;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.history.port.out.CodeChangesPort;
import de.kimmlingen.dddlens.application.history.port.out.HistoryPort;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Reads the changes of a project with {@code git log} and {@code git diff --numstat}; nothing is changed.
 */
public class GitCodeChangesAdapter implements CodeChangesPort {

    private static final String SEPARATOR = "\u001f";

    private static final Pattern COMMIT = Pattern.compile("[0-9a-f]{7,64}");

    private final GitCommands git;

    /**
     * Creates the adapter with {@code git} from the path.
     */
    public GitCodeChangesAdapter() {
        this("git");
    }

    /**
     * Creates the adapter for another git program, e.g. in tests.
     *
     * @param executable name or path of the git program
     */
    public GitCodeChangesAdapter(final String executable) {
        this.git = new GitCommands(executable);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Changes between(final Path repository, final String from, final String to, final int limit) {
        final String older = verified(repository, from);
        final String newer = verified(repository, to);
        final Result log = git.run(repository, "log", "--max-count=" + (limit + 1),
            "--format=%H" + SEPARATOR + "%ct" + SEPARATOR + "%an" + SEPARATOR + "%s", older + ".." + newer, "--");
        if (log.exitCode() != 0) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "git log failed: " + log.errors());
        }
        final List<HistoryPort.Commit> commits = new ArrayList<>();
        for (final String line : log.output().split("\n")) {
            final String[] parts = line.split(SEPARATOR, 4);
            if (parts.length == 4) {
                commits.add(new HistoryPort.Commit(parts[0], Instant.ofEpochSecond(Long.parseLong(parts[1])),
                    parts[2], parts[3]));
            }
        }
        final Result diff = git.run(repository, "diff", "--numstat", "--no-renames", older, newer, "--");
        if (diff.exitCode() != 0) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "git diff failed: " + diff.errors());
        }
        final List<FileChange> files = new ArrayList<>();
        for (final String line : diff.output().split("\n")) {
            final String[] parts = line.split("\t", 3);
            if (parts.length == 3) {
                files.add(new FileChange(parts[2].strip(), count(parts[0]), count(parts[1])));
            }
        }
        files.sort(Comparator.comparing(FileChange::path));
        final boolean more = commits.size() > limit;
        return new Changes(more ? commits.subList(0, limit) : commits, more, files);
    }

    private String verified(final Path repository, final String commit) {
        if (commit == null || !COMMIT.matcher(commit).matches()) {
            throw new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Not a commit: " + commit);
        }
        final Result result = git.run(repository, "rev-parse", "--verify", "--quiet", "--end-of-options",
            commit + "^{commit}");
        if (!result.successful()) {
            throw new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Commit " + commit + " is not in "
                + repository);
        }
        return result.output().strip();
    }

    private static Integer count(final String value) {
        return "-".equals(value) ? null : Integer.valueOf(value);
    }
}
