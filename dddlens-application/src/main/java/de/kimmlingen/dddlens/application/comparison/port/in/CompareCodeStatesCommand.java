package de.kimmlingen.dddlens.application.comparison.port.in;

import de.kimmlingen.dddlens.application.comparison.model.DiffOutput;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.port.in.WorkspaceProgress;
import de.kimmlingen.dddlens.domain.diff.DiffCondition;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Set;

/**
 * Compares two states of the code of one application of a workspace.
 *
 * @param workspaceFile the workspace file
 * @param application   name of the application; its project directory is the root of a git repository
 * @param from          older state: branch, tag or commit
 * @param to            newer state; {@code null} for what the project directory has checked out
 * @param options       how both states are analysed: with build, from classes or from sources
 * @param conditions    conditions for which the comparison counts as failed
 * @param output        where and how the result is written; {@code null} returns it only
 * @param progress      receiver of progress messages
 */
public record CompareCodeStatesCommand(Path workspaceFile, String application, String from, String to,
        RunOptions options, Set<DiffCondition> conditions, DiffOutput output, WorkspaceProgress progress) {

    /**
     * Validates the components.
     *
     * @param workspaceFile not {@code null}
     * @param application   not blank
     * @param from          not blank
     * @param to            state or {@code null}
     * @param options       options; {@code null} for {@link RunOptions#DEFAULT}
     * @param conditions    conditions; {@code null} becomes empty
     * @param output        output or {@code null}
     * @param progress      receiver; {@code null} reports nothing
     */
    public CompareCodeStatesCommand {
        Objects.requireNonNull(workspaceFile, "workspaceFile");
        if (application == null || application.isBlank()) {
            throw new IllegalArgumentException("the comparison needs an application");
        }
        if (from == null || from.isBlank()) {
            throw new IllegalArgumentException("the comparison needs an older state");
        }
        options = options == null ? RunOptions.DEFAULT : options;
        conditions = conditions == null ? Set.of() : Set.copyOf(conditions);
        progress = progress == null ? new WorkspaceProgress() {
        } : progress;
    }
}
