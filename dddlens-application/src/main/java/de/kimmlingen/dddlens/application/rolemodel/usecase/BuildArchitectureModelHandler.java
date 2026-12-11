package de.kimmlingen.dddlens.application.rolemodel.usecase;

import de.kimmlingen.dddlens.application.diagrams.service.DocumentationService;
import de.kimmlingen.dddlens.application.rolemodel.model.BuiltModel;
import de.kimmlingen.dddlens.application.rolemodel.port.in.BuildArchitectureModelUseCase;
import de.kimmlingen.dddlens.application.rolemodel.port.in.BuildModelCommand;
import de.kimmlingen.dddlens.application.rolemodel.port.in.BuildModelResult;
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
