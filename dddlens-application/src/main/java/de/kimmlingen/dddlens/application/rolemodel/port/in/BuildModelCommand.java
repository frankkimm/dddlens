package de.kimmlingen.dddlens.application.rolemodel.port.in;

import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Input of {@link BuildArchitectureModelUseCase}.
 *
 * @param configFile configuration file ({@code dddlens.yaml})
 * @param input      class input
 * @param strict     {@code true} to raise strict-capable warnings to errors
 */
public record BuildModelCommand(Path configFile, AnalysisInput input, boolean strict) {

    /**
     * Validates the components.
     *
     * @param configFile configuration file
     * @param input      class input
     * @param strict     strict mode
     */
    public BuildModelCommand {
        Objects.requireNonNull(configFile, "configFile");
        Objects.requireNonNull(input, "input");
    }
}
