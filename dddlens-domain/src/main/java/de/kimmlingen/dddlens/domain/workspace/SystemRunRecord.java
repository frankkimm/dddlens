package de.kimmlingen.dddlens.domain.workspace;

import java.util.Optional;

/**
 * How the system overview of the last run of all applications ended, kept with the records of the applications: made,
 * or failed with its cause, so that a system overview an earlier run left is known to be outdated, also after a
 * restart. Carries no time, as the records of the applications do not.
 *
 * @param successful {@code true} if the overview was made
 * @param message    cause of the failure, with the code of the error if it has one; {@code null} if it was made
 */
public record SystemRunRecord(boolean successful, String message) {

    /**
     * Validates the components.
     *
     * @param successful success
     * @param message    cause; set exactly when the overview failed
     */
    public SystemRunRecord {
        if (successful != (message == null)) {
            throw new IllegalArgumentException("a failed overview has a message, a successful one none");
        }
    }

    /**
     * Records how the overview of a run ended.
     *
     * @param result the result of the overview; {@code null} if the run made none
     * @return its record; empty if the run made no overview, e.g. because it covered selected applications only
     */
    public static Optional<SystemRunRecord> of(final SystemResult result) {
        if (result == null || result.skipped()) {
            return Optional.empty();
        }
        return Optional.of(result.failure() == null ? new SystemRunRecord(true, null)
            : new SystemRunRecord(false, result.failure()));
    }
}
