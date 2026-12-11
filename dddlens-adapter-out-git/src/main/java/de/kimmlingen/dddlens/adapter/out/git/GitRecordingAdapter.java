package de.kimmlingen.dddlens.adapter.out.git;

import de.kimmlingen.dddlens.adapter.out.git.GitCommands.Result;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.recording.port.out.RecordingPort;
import de.kimmlingen.dddlens.domain.recording.RepositoryState;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Records with the Git command line: {@code git status} limited to the paths of the workspace, then {@code git add}
 * and {@code git commit --only} with exactly the changed files, so that a prepared index of the user stays as it was.
 */
public class GitRecordingAdapter implements RecordingPort {

    /** Files in the Git folder that tell an operation in progress. */
    private static final Map<String, String> OPERATIONS = Map.of("MERGE_HEAD", "MERGE", "rebase-merge", "REBASE",
        "rebase-apply", "REBASE", "CHERRY_PICK_HEAD", "CHERRY_PICK", "REVERT_HEAD", "REVERT", "BISECT_LOG", "BISECT");

    private final GitCommands git;

    /**
     * Creates the adapter with {@code git} from the path.
     */
    public GitRecordingAdapter() {
        this("git");
    }

    /**
     * Creates the adapter with a Git executable.
     *
     * @param executable the executable
     */
    public GitRecordingAdapter(final String executable) {
        this.git = new GitCommands(executable);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public RepositoryState state(final Path repository) {
        final Result directory;
        try {
            directory = git.run(repository, "rev-parse", "--absolute-git-dir");
        } catch (final DddlensException e) {
            return RepositoryState.NONE;
        }
        if (!directory.successful()) {
            return RepositoryState.NONE;
        }
        final Path gitDirectory = Path.of(directory.output().strip());
        String operation = null;
        for (final Map.Entry<String, String> marker : OPERATIONS.entrySet()) {
            if (Files.exists(gitDirectory.resolve(marker.getKey()))) {
                operation = marker.getValue();
            }
        }
        final Result branch = git.run(repository, "symbolic-ref", "--quiet", "--short", "HEAD");
        final boolean identity = !value(repository, "user.name").isEmpty() && !value(repository, "user.email")
            .isEmpty();
        return new RepositoryState(true, branch.successful() ? branch.output().strip() : null, operation, identity);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<String> changes(final Path repository, final List<Path> paths) {
        final List<String> arguments = new ArrayList<>(List.of("status", "--porcelain=v1", "-z",
            "--untracked-files=all", "--"));
        paths.forEach(path -> arguments.add(relative(repository, path)));
        final Result result = git.run(repository, arguments.toArray(String[]::new));
        if (!result.successful()) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "git status failed: " + result.errors());
        }
        final TreeSet<String> files = new TreeSet<>();
        final String[] entries = result.output().split("\0");
        for (int index = 0; index < entries.length; index++) {
            final String entry = entries[index];
            if (entry.length() < 4) {
                continue;
            }
            files.add(entry.substring(3));
            if (entry.charAt(0) == 'R' || entry.charAt(0) == 'C') {
                // a rename or copy names the old path in the next entry
                index++;
                if (index < entries.length) {
                    files.add(entries[index]);
                }
            }
        }
        return List.copyOf(files);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public String commit(final Path repository, final List<String> files, final String message) {
        if (files.isEmpty()) {
            throw new IllegalArgumentException("nothing to commit");
        }
        final List<String> add = new ArrayList<>(List.of("add", "-A", "--"));
        add.addAll(files);
        check(git.run(repository, add.toArray(String[]::new)), "git add");
        final List<String> commit = new ArrayList<>(List.of("commit", "--only", "-m", message, "--"));
        commit.addAll(files);
        check(git.run(repository, commit.toArray(String[]::new)), "git commit");
        final Result head = git.run(repository, "rev-parse", "HEAD");
        check(head, "git rev-parse");
        return head.output().strip();
    }

    private String value(final Path repository, final String key) {
        final Result result = git.run(repository, "config", "--get", key);
        return result.successful() ? result.output().strip() : "";
    }

    private static String relative(final Path repository, final Path path) {
        final Path root = repository.toAbsolutePath().normalize();
        final Path absolute = root.resolve(path).toAbsolutePath().normalize();
        final String relative = root.relativize(absolute).toString().replace('\\', '/');
        return relative.isEmpty() ? "." : relative;
    }

    private static void check(final Result result, final String what) {
        if (!result.successful()) {
            final String output = (result.errors() + "\n" + result.output()).strip();
            throw new DddlensException(DddlensException.INVALID_INPUT, what + " failed: " + output);
        }
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public void init(final Path directory) {
        final Result result = git.run(directory, "init", "-q");
        if (result.exitCode() != 0) {
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "git init failed in " + directory + ": "
                + result.errors().strip());
        }
    }
}
