package de.kimmlingen.dddlens.application.comparison.model;

import de.kimmlingen.dddlens.domain.diff.DiffCondition;
import de.kimmlingen.dddlens.domain.diff.ModelDiff;
import de.kimmlingen.dddlens.domain.diff.SystemDiff;
import de.kimmlingen.dddlens.domain.output.Document;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Result of comparing two states of a workspace: one comparison per application and the comparison of the system
 * overview.
 *
 * @param name                name of the workspace: the name of the workspace file without extension
 * @param from                older state: the resolved commit, shortened
 * @param to                  newer state: the resolved commit, shortened, or {@link #WORKING_COPY}
 * @param applications        comparison per application, in the order of the workspace file
 * @param system              comparison of the system overview; {@code null} if it was not compared
 * @param systemSkippedReason why the system overview was not compared; {@code null} if it was
 * @param report              the report; {@code null} until it is written
 * @param export              the machine-readable result; {@code null} until it is written
 * @param writtenFiles        written files
 * @param metConditions       met conditions with the number of changes meeting them
 */
public record WorkspaceDiff(String name, String from, String to, List<ApplicationDiff> applications,
        SystemDiff system, String systemSkippedReason, Document report, Document export, List<Path> writtenFiles,
        Map<DiffCondition, Integer> metConditions) {

    /** Label of the working copy as newer state. */
    public static final String WORKING_COPY = "working copy";

    /** Reason the system overview was skipped: only selected applications were compared. */
    public static final String SKIPPED_SELECTION = "selection";

    /** Reason the system overview was skipped: one of the states has no export of it. */
    public static final String SKIPPED_MISSING = "missing";

    /**
     * Validates and normalises the components.
     *
     * @param name                not {@code null}
     * @param from                not {@code null}
     * @param to                  not {@code null}
     * @param applications        comparisons; {@code null} becomes empty
     * @param system              comparison or {@code null}
     * @param systemSkippedReason reason; required exactly without system comparison
     * @param report              report or {@code null}
     * @param export              result or {@code null}
     * @param writtenFiles        files; {@code null} becomes empty
     * @param metConditions       conditions; {@code null} becomes empty
     */
    public WorkspaceDiff {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        applications = applications == null ? List.of() : List.copyOf(applications);
        if (system == null == (systemSkippedReason == null)) {
            throw new IllegalArgumentException("either the system is compared or a reason says why not");
        }
        writtenFiles = writtenFiles == null ? List.of() : List.copyOf(writtenFiles);
        metConditions = ModelDiffResult.conditions(metConditions);
    }

    /**
     * Returns the comparisons of the compared applications.
     *
     * @return the diffs in the order of the applications
     */
    public List<ModelDiff> diffs() {
        return applications.stream().filter(application -> application.diff() != null).map(ApplicationDiff::diff)
            .toList();
    }

    /**
     * Counts the applications that exist in one state only.
     *
     * @return the number of added and removed applications
     */
    public int addedOrRemovedApplications() {
        return (int) applications.stream().filter(application -> application.state() == ApplicationDiff.State.ADDED
            || application.state() == ApplicationDiff.State.REMOVED).count();
    }

    /**
     * Tells whether nothing changed in any application and in the system overview.
     *
     * @return {@code true} without any change
     */
    public boolean empty() {
        return applications.stream().noneMatch(ApplicationDiff::changed) && (system == null || system.empty());
    }

    /**
     * Returns the result with report, export, written files and met conditions.
     *
     * @param newReport  the report
     * @param newExport  the machine-readable result
     * @param files      written files
     * @param conditions met conditions
     * @return the completed result
     */
    public WorkspaceDiff completed(final Document newReport, final Document newExport, final List<Path> files,
            final Map<DiffCondition, Integer> conditions) {
        return new WorkspaceDiff(name, from, to, applications, system, systemSkippedReason, newReport, newExport,
            files, conditions);
    }

    /**
     * Tells whether a condition is met.
     *
     * @return {@code true} if at least one condition is met
     */
    public boolean failed() {
        return !metConditions.isEmpty();
    }
}
