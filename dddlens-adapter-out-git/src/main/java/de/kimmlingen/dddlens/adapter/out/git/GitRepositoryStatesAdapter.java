package de.kimmlingen.dddlens.adapter.out.git;

import de.kimmlingen.dddlens.adapter.out.git.GitCommands.Result;
import de.kimmlingen.dddlens.application.comparison.model.CodeStates;
import de.kimmlingen.dddlens.application.comparison.model.CodeStates.CodeState;
import de.kimmlingen.dddlens.application.comparison.port.out.RepositoryStatesPort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Lists the states of a repository with the installed git, only with reading commands ({@code symbolic-ref},
 * {@code log}, {@code for-each-ref}). A merge is described by the first line of its description, since its subject
 * mostly only says what was merged.
 */
public class GitRepositoryStatesAdapter implements RepositoryStatesPort {

    private static final Pattern COMMIT = Pattern.compile("[0-9a-f]{40}([0-9a-f]{24})?");

    private static final String FIELD = "\u001f";

    private static final String RECORD = "\u001e";

    private static final Pattern LINE_BREAKS = Pattern.compile("^[\\r\\n]+|[\\r\\n]+$");

    /** Fields of {@code git log}: commit, time, parents, subject, body. */
    private static final String LOG_FORMAT = "--format=%H%x1f%cI%x1f%P%x1f%s%x1f%b%x1e";

    /** Fields of {@code git for-each-ref} for branches: name, commit, time, parents, subject, body. */
    private static final String BRANCH_FORMAT = "--format=%(refname)%1f%(objectname)%1f%(committerdate:iso-strict)"
        + "%1f%(parent)%1f%(contents:subject)%1f%(contents:body)%1e";

    /**
     * Fields of {@code git for-each-ref} for tags, of the tag and of the commit an annotated tag points to: name,
     * object, commit, time of the object, time of the commit, parents, subject of the commit, body of the commit.
     */
    private static final String TAG_FORMAT = "--format=%(refname)%1f%(objectname)%1f%(*objectname)"
        + "%1f%(committerdate:iso-strict)%1f%(*committerdate:iso-strict)%1f%(parent)%(*parent)"
        + "%1f%(subject)%(*subject)%1f%(*body)%1e";

    private static final int SHORT = 8;

    private final GitCommands git;

    /**
     * Creates the adapter with {@code git} from the path.
     */
    public GitRepositoryStatesAdapter() {
        this.git = new GitCommands("git");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public CodeStates states(final Path repository, final int commits, final int names) {
        final Result symbolic = git.run(repository, "symbolic-ref", "--quiet", "--short", "HEAD");
        final String branch = symbolic.successful() && !symbolic.output().isBlank() ? symbolic.output().strip()
            : null;
        final List<CodeState> log = log(repository, "-n", String.valueOf(Math.max(1, commits)), "--first-parent",
            "HEAD");
        if (log.isEmpty()) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "The repository " + repository
                + " has no commit yet");
        }
        final List<CodeState> branches = new ArrayList<>(refs(repository, "refs/heads", names, false));
        branches.addAll(refs(repository, "refs/remotes", names, true));
        return new CodeStates(branch, log.getFirst(), log, branches, tags(repository, names));
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<CodeState> describe(final Path repository, final String commit) {
        if (commit == null || !COMMIT.matcher(commit).matches()) {
            return Optional.empty();
        }
        return log(repository, "-n", "1", commit).stream().findFirst();
    }

    private List<CodeState> log(final Path repository, final String... range) {
        final List<String> arguments = new ArrayList<>(List.of("log", "--no-color", LOG_FORMAT));
        arguments.addAll(List.of(range));
        arguments.add("--");
        final Result result = git.run(repository, arguments.toArray(String[]::new));
        if (!result.successful()) {
            return List.of();
        }
        final List<CodeState> states = new ArrayList<>();
        for (final String entry : records(result.output())) {
            final String[] fields = entry.split(FIELD, -1);
            if (fields.length < 5) {
                continue;
            }
            states.add(new CodeState(fields[0].substring(0, SHORT), fields[0], time(fields[1]),
                subject(fields[2], fields[3], fields[4]), false));
        }
        return states;
    }

    private List<CodeState> refs(final Path repository, final String prefix, final int names, final boolean remote) {
        final Result result = git.run(repository, "for-each-ref", "--sort=-committerdate", "--count="
            + Math.max(1, names), BRANCH_FORMAT, prefix);
        if (!result.successful()) {
            return List.of();
        }
        final List<CodeState> states = new ArrayList<>();
        for (final String entry : records(result.output())) {
            final String[] fields = entry.split(FIELD, -1);
            if (fields.length < 6 || fields[0].endsWith("/HEAD") || !COMMIT.matcher(fields[1]).matches()) {
                continue;
            }
            states.add(new CodeState(shortName(fields[0], remote ? "refs/remotes/" : "refs/heads/"), fields[1],
                time(fields[2]), subject(fields[3], fields[4], fields[5]), remote));
        }
        return states;
    }

    private List<CodeState> tags(final Path repository, final int names) {
        final Result result = git.run(repository, "for-each-ref", "--sort=-creatordate", "--count="
            + Math.max(1, names), TAG_FORMAT, "refs/tags");
        if (!result.successful()) {
            return List.of();
        }
        final List<CodeState> states = new ArrayList<>();
        for (final String entry : records(result.output())) {
            final String[] fields = entry.split(FIELD, -1);
            if (fields.length < 8) {
                continue;
            }
            final boolean annotated = !fields[2].isBlank();
            final String commit = annotated ? fields[2] : fields[1];
            if (!COMMIT.matcher(commit).matches()) {
                // a tag of something else than a commit, e.g. of a tree, is no state of the code
                continue;
            }
            states.add(new CodeState(shortName(fields[0], "refs/tags/"), commit,
                time(annotated ? fields[4] : fields[3]), subject(fields[5], fields[6], fields[7]), false));
        }
        return states;
    }

    private static List<String> records(final String output) {
        final List<String> records = new ArrayList<>();
        for (final String entry : output.split(RECORD)) {
            // only line breaks around a record: strip() would also take the separators of empty fields at its end,
            // which Java counts as white space
            final String trimmed = LINE_BREAKS.matcher(entry).replaceAll("");
            if (!trimmed.isEmpty()) {
                records.add(trimmed);
            }
        }
        return records;
    }

    private static String shortName(final String ref, final String prefix) {
        return ref.startsWith(prefix) ? ref.substring(prefix.length()) : ref;
    }

    /** The subject, for a merge the first line of the description if there is one. */
    private static String subject(final String parents, final String subject, final String body) {
        if (parents.strip().split("\\s+").length > 1) {
            for (final String line : body.split("\\R")) {
                if (!line.isBlank()) {
                    return line.strip();
                }
            }
        }
        return subject.strip();
    }

    private static Instant time(final String text) {
        try {
            return text.isBlank() ? null : OffsetDateTime.parse(text.strip()).toInstant();
        } catch (final DateTimeParseException e) {
            return null;
        }
    }
}
