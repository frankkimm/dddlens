package de.kimmlingen.dddlens.application.workspace.port.in;

import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Set;

/**
 * Input of {@link RunWorkspaceUseCase}.
 *
 * @param workspaceFile the workspace file
 * @param applications  names of the applications to run; empty for all
 * @param options       options of the run
 * @param progress      observer of the run
 */
public record RunWorkspaceCommand(Path workspaceFile, Set<String> applications, RunOptions options,
        WorkspaceProgress progress) {

    /**
     * Validates the file and fills in defaults.
     *
     * @param workspaceFile the workspace file; must not be {@code null}
     * @param applications  names or {@code null} for all
     * @param options       options or {@code null} for {@link RunOptions#DEFAULT}
     * @param progress      observer or {@code null} for {@link WorkspaceProgress#NONE}
     */
    public RunWorkspaceCommand {
        Objects.requireNonNull(workspaceFile, "workspaceFile");
        applications = applications == null ? Set.of() : Set.copyOf(applications);
        options = Objects.requireNonNullElse(options, RunOptions.DEFAULT);
        progress = Objects.requireNonNullElse(progress, WorkspaceProgress.NONE);
    }
}
