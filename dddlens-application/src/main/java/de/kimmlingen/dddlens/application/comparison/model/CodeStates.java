package de.kimmlingen.dddlens.application.comparison.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * The states of the repository of a project directory to choose from when comparing two states of its code: what is
 * checked out, the last commits on it, the branches and the tags.
 *
 * @param branch   the checked out branch; {@code null} if the project directory is at a commit without branch
 * @param head     the checked out commit
 * @param commits  the last commits on the checked out branch along its first parents, newest first
 * @param branches local branches and branches of the remote, the last changed first
 * @param tags     tags, the newest first
 */
public record CodeStates(String branch, CodeState head, List<CodeState> commits, List<CodeState> branches,
        List<CodeState> tags) {

    /**
     * Validates the components and copies the lists.
     *
     * @param branch   branch or {@code null}
     * @param head     not {@code null}
     * @param commits  not {@code null}
     * @param branches not {@code null}
     * @param tags     not {@code null}
     */
    public CodeStates {
        Objects.requireNonNull(head, "head");
        commits = List.copyOf(commits);
        branches = List.copyOf(branches);
        tags = List.copyOf(tags);
    }

    /**
     * One state: a commit, possibly under the name of a branch or tag.
     *
     * @param name    the name to give as state: branch, tag or the short commit
     * @param commit  the full commit
     * @param time    time of the commit
     * @param subject first line of the message; for a merge the first line of its description if there is one
     * @param remote  {@code true} for a branch only on the remote
     */
    public record CodeState(String name, String commit, Instant time, String subject, boolean remote) {

        /**
         * Validates the components.
         *
         * @param name    not {@code null}
         * @param commit  not {@code null}
         * @param time    time or {@code null} if unknown
         * @param subject text, empty if none
         * @param remote  only on the remote
         */
        public CodeState {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(commit, "commit");
            subject = subject == null ? "" : subject;
        }
    }

    /**
     * The outcome of checking a state as typed.
     *
     * @param state   the state as typed
     * @param found   the commit it names; {@code null} if it names none
     * @param problem why it names none; {@code null} if found
     */
    public record Check(String state, CodeState found, String problem) {
    }
}
