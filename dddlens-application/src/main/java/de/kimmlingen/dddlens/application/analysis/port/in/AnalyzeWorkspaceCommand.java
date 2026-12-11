package de.kimmlingen.dddlens.application.analysis.port.in;

import de.kimmlingen.dddlens.application.analysis.model.AnalysisOptions;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Set;

/**
 * Analyses the applications of a workspace and proposes their configurations.
 *
 * @param workspaceFile the workspace file
 * @param applications  names of the applications to analyse, empty for all
 * @param runOptions    builds, time limit and repository, as for a workspace run
 * @param options       profile, base package and language
 * @param progress      receiver of progress messages
 */
public record AnalyzeWorkspaceCommand(Path workspaceFile, Set<String> applications, RunOptions runOptions,
        AnalysisOptions options, AnalysisProgress progress) {

    /**
     * Validates the command.
     *
     * @param workspaceFile not {@code null}
     * @param applications  {@code null} becomes empty
     * @param runOptions    {@code null} becomes the defaults
     * @param options       {@code null} becomes the defaults
     * @param progress      {@code null} becomes none
     */
    public AnalyzeWorkspaceCommand {
        Objects.requireNonNull(workspaceFile, "workspaceFile");
        applications = applications == null ? Set.of() : Set.copyOf(applications);
        runOptions = Objects.requireNonNullElse(runOptions, RunOptions.DEFAULT);
        options = Objects.requireNonNullElse(options, AnalysisOptions.DEFAULT);
        progress = Objects.requireNonNullElse(progress, AnalysisProgress.NONE);
    }
}
