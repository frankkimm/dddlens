package de.kimmlingen.dddlens.application.usecase;

import de.kimmlingen.dddlens.application.model.BuiltModel;
import de.kimmlingen.dddlens.application.port.in.BuildArchitectureModelUseCase;
import de.kimmlingen.dddlens.application.port.in.BuildModelCommand;
import de.kimmlingen.dddlens.application.port.in.BuildModelResult;
import de.kimmlingen.dddlens.application.service.DocumentationService;
import java.util.Objects;

/**
 * Builds the architecture model of one application with the shared documentation flow.
 */
public class BuildArchitectureModelHandler implements BuildArchitectureModelUseCase {

    private final DocumentationService documentation;

    /**
     * Creates the handler.
     *
     * @param documentation shared documentation flow
     */
    public BuildArchitectureModelHandler(final DocumentationService documentation) {
        this.documentation = Objects.requireNonNull(documentation, "documentation");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public BuildModelResult execute(final BuildModelCommand command) {
        final BuiltModel built = documentation.buildModel(command.configFile(), command.input(), command.strict());
        return new BuildModelResult(built.model(), built.configuration());
    }
}
