package de.kimmlingen.dddlens.domain.workspace;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * How the last run of an application ended, kept next to the entry page of a workspace so that the state is known
 * without running again: successful, or failed with the step and the cause. Carries no time, so that the record of an
 * unchanged result stays the same file.
 *
 * @param application name of the application
 * @param successful  {@code true} if the run succeeded
 * @param stage       step that failed; {@code null} if it succeeded
 * @param message     cause of the failure; {@code null} if it succeeded
 */
public record RunRecord(String application, boolean successful, FailureStage stage, String message) {

    /**
     * Validates the components.
     *
     * @param application not blank
     * @param successful  success
     * @param stage       step; set exactly when the run failed
     * @param message     cause; set exactly when the run failed
     */
    public RunRecord {
        if (application == null || application.isBlank()) {
            throw new IllegalArgumentException("application must not be blank");
        }
        if (successful != (stage == null) || successful != (message == null)) {
            throw new IllegalArgumentException("a failed run has a stage and a message, a successful run neither: "
                + application);
        }
    }

    /**
     * Records the result of a run.
     *
     * @param result the result of one application
     * @return its record
     */
    public static RunRecord of(final ApplicationResult result) {
        Objects.requireNonNull(result, "result");
        return result.failed() ? new RunRecord(result.name(), false, result.failure().stage(),
            result.failure().message()) : new RunRecord(result.name(), true, null, null);
    }

    /**
     * Merges the records of a run into those of earlier runs: the applications of this run get their new record,
     * the others keep theirs, applications no longer in the workspace are dropped.
     *
     * @param earlier      records of earlier runs
     * @param results      results of this run
     * @param applications names of the applications of the workspace
     * @return the records, sorted by application
     */
    public static List<RunRecord> merge(final List<RunRecord> earlier, final List<ApplicationResult> results,
            final List<String> applications) {
        final Map<String, RunRecord> merged = new TreeMap<>();
        earlier.stream().filter(record -> applications.contains(record.application()))
            .forEach(record -> merged.put(record.application(), record));
        results.forEach(result -> merged.put(result.name(), of(result)));
        return merged.values().stream().sorted(Comparator.comparing(RunRecord::application)).toList();
    }
}
