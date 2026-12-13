package de.kimmlingen.dddlens.application.deployment.model;

import java.nio.file.Path;
import java.util.Objects;

/**
 * A copy of a repository at a branch, tag or commit, fetched for deliveries, or why there is none.
 *
 * @param repository address as given
 * @param ref        branch, tag or commit as given
 * @param directory  folder of the copy; {@code null} without a copy
 * @param commit     full hash of the checked out commit; empty without a copy
 * @param status     what happened
 * @param message    why there is no copy; empty with a copy
 */
public record FetchedState(String repository, String ref, Path directory, String commit, Status status,
        String message) {

    /**
     * Validates.
     *
     * @param repository not {@code null}
     * @param ref        not {@code null}
     * @param directory  required with a copy
     * @param commit     {@code null} becomes empty
     * @param status     not {@code null}
     * @param message    {@code null} becomes empty
     */
    public FetchedState {
        Objects.requireNonNull(repository, "repository");
        Objects.requireNonNull(ref, "ref");
        Objects.requireNonNull(status, "status");
        if (status.copied() && directory == null) {
            throw new IllegalArgumentException("a copy needs a folder");
        }
        commit = commit == null ? "" : commit.strip();
        message = message == null ? "" : message;
    }

    /**
     * No copy.
     *
     * @param repository address
     * @param ref        reference
     * @param status     why
     * @param message    the message
     * @return the state
     */
    public static FetchedState missing(final String repository, final String ref, final Status status,
            final String message) {
        return new FetchedState(repository, ref, null, null, status, message);
    }

    /**
     * Whether there is a copy.
     *
     * @return {@code true} with a copy
     */
    public boolean available() {
        return status.copied();
    }

    /** What happened when fetching. */
    public enum Status {

        /** The state was fetched. */
        FETCHED(true),

        /** An existing copy of the state was used without network access. */
        REUSED(true),

        /** The repository has no such branch, tag or commit. */
        UNKNOWN_REF(false),

        /** The repository could not be reached or the copy could not be made. */
        FAILED(false);

        private final boolean copied;

        Status(final boolean copied) {
            this.copied = copied;
        }

        /**
         * Whether there is a copy in this status.
         *
         * @return {@code true} if so
         */
        public boolean copied() {
            return copied;
        }
    }
}
