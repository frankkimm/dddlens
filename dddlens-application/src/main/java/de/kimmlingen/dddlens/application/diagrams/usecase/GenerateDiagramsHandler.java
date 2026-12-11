package de.kimmlingen.dddlens.application.diagrams.usecase;

import de.kimmlingen.dddlens.application.diagrams.model.GeneratedOutput;
import de.kimmlingen.dddlens.application.diagrams.port.in.GenerateDiagramsCommand;
import de.kimmlingen.dddlens.application.diagrams.port.in.GenerateDiagramsUseCase;
import de.kimmlingen.dddlens.application.diagrams.port.in.GenerationResult;
import de.kimmlingen.dddlens.application.diagrams.service.DocumentationService;
import de.kimmlingen.dddlens.application.rolemodel.model.BuiltModel;
import java.util.Objects;

/**
 * Renders all diagrams, the assignment report and the model export of a model with the shared documentation flow.
 */
public class GenerateDiagramsHandler implements GenerateDiagramsUseCase {

    private final DocumentationService documentation;

    /**
     * Creates the handler.
     *
     * @param documentation shared documentation flow
     */
    public GenerateDiagramsHandler(final DocumentationService documentation) {
        this.documentation = Objects.requireNonNull(documentation, "documentation");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public GenerationResult execute(final GenerateDiagramsCommand command) {
        final GeneratedOutput output = documentation.generate(
            new BuiltModel(command.model().model(), command.model().configuration()), command.input(),
            command.outputDirectory());
        return new GenerationResult(output.files(), output.findings(), output.report());
    }
}
