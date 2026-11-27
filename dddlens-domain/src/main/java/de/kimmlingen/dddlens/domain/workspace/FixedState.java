package de.kimmlingen.dddlens.domain.workspace;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * A fixed state of a project directory: a commit or a tag of its repository, analysed in a copy of its own instead of
 * what the directory has checked out.
 *
 * @param commit full hash of the commit, or {@code null} if a tag names the state
 * @param tag    name of the tag, or {@code null} if a commit names the state
 */
public record FixedState(String commit, String tag) {

    private static final Pattern FULL_HASH = Pattern.compile("[0-9a-f]{40}|[0-9a-f]{64}");

    /**
     * Checks that exactly one of commit and tag is given and that a commit is a full hash.
     *
     * @param commit full hash or {@code null}; a blank value counts as missing, upper case is lowered
     * @param tag    tag or {@code null}; a blank value counts as missing
     */
    public FixedState {
        commit = commit == null || commit.isBlank() ? null : commit.strip().toLowerCase(Locale.ROOT);
        tag = tag == null || tag.isBlank() ? null : tag.strip();
        if ((commit == null) == (tag == null)) {
            throw new IllegalArgumentException("a fixed state needs exactly one of commit and tag");
        }
        if (commit != null && !FULL_HASH.matcher(commit).matches()) {
            throw new IllegalArgumentException("commit '" + commit + "' is not a full hash; a branch is no fixed state");
        }
    }

    /**
     * Creates the state of a commit.
     *
     * @param commit full hash
     * @return the state
     */
    public static FixedState ofCommit(final String commit) {
        return new FixedState(commit, null);
    }
}
