package de.kimmlingen.dddlens.application.port.in;

import de.kimmlingen.dddlens.application.model.AnalysisInput;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Input of {@link GenerateDiagramsUseCase}.
 *
 * @param model           model and configuration
 * @param input           class input
 * @param outputDirectory output directory
 */
public record GenerateDiagramsCommand(BuildModelResult model, AnalysisInput input, Path outputDirectory) {

    /**
     * Validates the components.
     *
     * @param model           model and configuration
     * @param input           class input
     * @param outputDirectory output directory
     */
    public GenerateDiagramsCommand {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(outputDirectory, "outputDirectory");
    }
}
