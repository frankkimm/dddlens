package de.kimmlingen.dddlens.domain.recording;

/**
 * State of the Git repository of a workspace, as far as recording a run depends on it.
 *
 * @param available {@code true} if the folder of the workspace is in a repository and Git can be run
 * @param branch    current branch; {@code null} if detached or unknown
 * @param operation an operation in progress, e.g. {@code MERGE} or {@code REBASE}; {@code null} for none
 * @param identity  {@code true} if name and e-mail of the author are set
 */
public record RepositoryState(boolean available, String branch, String operation, boolean identity) {

    /** No repository or no Git. */
    public static final RepositoryState NONE = new RepositoryState(false, null, null, false);
}
