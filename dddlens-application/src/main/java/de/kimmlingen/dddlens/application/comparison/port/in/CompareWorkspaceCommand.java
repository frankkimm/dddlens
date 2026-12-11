package de.kimmlingen.dddlens.application.comparison.port.in;

import de.kimmlingen.dddlens.application.comparison.model.DiffOutput;
import de.kimmlingen.dddlens.domain.diff.DiffCondition;
import java.nio.file.Path;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Input of {@link CompareWorkspaceUseCase}.
 *
 * @param workspaceFile workspace file in the working copy of a repository
 * @param fromRef       older state: commit, branch or tag
 * @param toRef         newer state; {@code null} for the working copy
 * @param applications  applications to compare; empty for all, then with the system overview
 * @param conditions    conditions for which the comparison counts as failed
 * @param output        where and how the result is written
 */
public record CompareWorkspaceCommand(Path workspaceFile, String fromRef, String toRef, Set<String> applications,
        Set<DiffCondition> conditions, DiffOutput output) {

    /**
     * Validates and normalises the components.
     *
     * @param workspaceFile not {@code null}; made absolute
     * @param fromRef       not blank
     * @param toRef         state or {@code null}; blank becomes {@code null}
     * @param applications  names; {@code null} becomes empty
     * @param conditions    conditions; {@code null} becomes empty
     * @param output        output; {@code null} returns the result only
     */
    public CompareWorkspaceCommand {
        Objects.requireNonNull(workspaceFile, "workspaceFile");
        workspaceFile = workspaceFile.toAbsolutePath().normalize();
        if (fromRef == null || fromRef.isBlank()) {
            throw new IllegalArgumentException("the older state must be given");
        }
        toRef = toRef == null || toRef.isBlank() ? null : toRef;
        applications = applications == null ? Set.of()
            : Collections.unmodifiableSet(new LinkedHashSet<>(applications));
        conditions = conditions == null || conditions.isEmpty() ? Set.of()
            : Collections.unmodifiableSet(EnumSet.copyOf(conditions));
        output = output == null ? DiffOutput.inMemory() : output;
    }
}
