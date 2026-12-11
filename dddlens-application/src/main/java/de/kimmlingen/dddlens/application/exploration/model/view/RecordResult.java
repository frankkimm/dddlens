package de.kimmlingen.dddlens.application.exploration.model.view;

import java.util.List;

/**
 * Outcome of recording the outputs of a run as a commit.
 *
 * @param committed {@code true} if a commit was made
 * @param commit    id of the commit; {@code null} without one
 * @param message   message of the commit; {@code null} without one
 * @param files     the changed files of the workspace, relative to the root of the repository
 * @param reason    why there is no commit, e.g. {@code NOTHING_CHANGED}; {@code null} with one
 * @param detail    output of Git when the commit was rejected, e.g. by a hook; {@code null} otherwise
 */
public record RecordResult(boolean committed, String commit, String message, List<String> files, String reason,
        String detail) {

    /**
     * Copies the files.
     *
     * @param committed any
     * @param commit    any
     * @param message   any
     * @param files     {@code null} becomes empty
     * @param reason    any
     * @param detail    any
     */
    public RecordResult {
        files = files == null ? List.of() : List.copyOf(files);
    }
}
