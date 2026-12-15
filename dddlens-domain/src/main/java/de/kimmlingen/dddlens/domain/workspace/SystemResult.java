package de.kimmlingen.dddlens.domain.workspace;

import java.nio.file.Path;

/**
 * Result of the system overview of a workspace run.
 *
 * @param output       output directory of the system, {@code null} if no overview was made
 * @param report       system report, {@code null} if none was written
 * @param findingCount number of findings with severity error or warning
 * @param errorCount   number of findings with severity error
 * @param failure      why the overview failed, {@code null} if it did not fail
 * @param skipped      {@code true} if no overview was made, because the run covered selected applications only
 */
public record SystemResult(Path output, Path report, long findingCount, long errorCount, String failure,
        boolean skipped) {

    /**
     * Validates the counts.
     *
     * @param output       output directory or {@code null}
     * @param report       report or {@code null}
     * @param findingCount findings, not negative
     * @param errorCount   errors, not negative and not more than the findings
     * @param failure      failure or {@code null}
     * @param skipped      skipped
     */
    public SystemResult {
        if (findingCount < 0 || errorCount < 0 || errorCount > findingCount) {
            throw new IllegalArgumentException("invalid counts " + findingCount + "/" + errorCount);
        }
    }

    /**
     * Result of a run with selected applications: no overview.
     *
     * @return the result
     */
    public static SystemResult skippedForSelection() {
        return new SystemResult(null, null, 0, 0, null, true);
    }

    /**
     * Result of an overview that could not be made.
     *
     * @param output  output directory
     * @param failure reason; without one the result still counts as failed
     * @return the result
     */
    public static SystemResult failed(final Path output, final String failure) {
        return new SystemResult(output, null, 0, 0, failure == null || failure.isBlank() ? "failed without reason"
            : failure, false);
    }

    /**
     * Outcome of the overview.
     *
     * @return the outcome
     */
    public SystemOutcome outcome() {
        if (skipped) {
            return SystemOutcome.SKIPPED;
        }
        if (failure != null || errorCount > 0) {
            return SystemOutcome.FAILED;
        }
        return findingCount > 0 ? SystemOutcome.WITH_FINDINGS : SystemOutcome.SUCCESSFUL;
    }

    /**
     * Outcome as short English text for summaries and the entry page.
     *
     * @return e.g. {@code successful}, {@code with findings – 2 finding(s)}, {@code written – 1 error finding(s)} for an
     *         overview written with error findings, or {@code failed – <cause>} for one that could not be written
     */
    public String describe() {
        return switch (outcome()) {
            case SUCCESSFUL -> "successful";
            case WITH_FINDINGS -> "with findings – " + findingCount + " finding(s)";
            case FAILED -> failure != null ? "failed – " + failure : "written – " + errorCount + " error finding(s)";
            case SKIPPED -> "not made in this run (selected applications only)";
        };
    }

    /**
     * Whether the overview was written to its folder: made and not stopped by a failure, also with error findings.
     *
     * @return {@code true} if its folder holds it
     */
    public boolean written() {
        return output != null && !skipped && failure == null;
    }

    /**
     * Whether the overview failed.
     *
     * @return {@code true} if it failed
     */
    public boolean failed() {
        return outcome() == SystemOutcome.FAILED;
    }

    /**
     * Outcome of the system overview.
     */
    public enum SystemOutcome {

        /** Written without findings. */
        SUCCESSFUL,

        /** Written with warnings. */
        WITH_FINDINGS,

        /** Not written or written with errors. */
        FAILED,

        /** Not made, because the run covered selected applications only. */
        SKIPPED
    }
}
