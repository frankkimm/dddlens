package de.kimmlingen.dddlens.application.diagrams.port.in;

/**
 * Renders the diagrams and the assignment report of a model and writes them.
 */
public interface GenerateDiagramsUseCase {

    /**
     * Generates all outputs.
     *
     * @param command model, configuration, class input and output directory
     * @return written files and findings
     */
    GenerationResult execute(GenerateDiagramsCommand command);
}
