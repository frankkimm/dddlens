package de.kimmlingen.dddlens.application.correction.port.in;

import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Set;

/**
 * Input of {@link ShowEffectiveConfigurationUseCase}.
 *
 * @param workspaceFile the workspace file
 * @param applications  names of the applications to show; empty for all
 * @param options       options of the run, e.g. without builds
 */
public record ShowEffectiveConfigurationCommand(Path workspaceFile, Set<String> applications, RunOptions options) {

    /**
     * Validates the input.
     *
     * @param workspaceFile not {@code null}
     * @param applications  {@code null} becomes all
     * @param options       {@code null} becomes the defaults
     */
    public ShowEffectiveConfigurationCommand {
        Objects.requireNonNull(workspaceFile, "workspaceFile");
        applications = applications == null ? Set.of() : Set.copyOf(applications);
        options = options == null ? RunOptions.DEFAULT : options;
    }
}
