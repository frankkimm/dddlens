package de.kimmlingen.dddlens.application.rolemodel.port.in;

/**
 * Builds the architecture model of an application from its configuration and class files.
 */
public interface BuildArchitectureModelUseCase {

    /**
     * Builds the model.
     *
     * @param command configuration file, class input and mode
     * @return the model with its configuration
     */
    BuildModelResult execute(BuildModelCommand command);
}
