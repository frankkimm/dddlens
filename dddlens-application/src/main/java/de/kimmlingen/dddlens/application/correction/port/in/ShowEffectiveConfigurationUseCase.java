package de.kimmlingen.dddlens.application.correction.port.in;

/**
 * Shows the configuration a run of the applications of a workspace works with: the entries of the file, those the
 * conventions add, which conventions hold and what they decide, and the entries of the file a convention covers.
 */
public interface ShowEffectiveConfigurationUseCase {

    /**
     * Builds the model of each selected application and returns its effective configuration.
     *
     * @param command workspace, applications and options of the run
     * @return the effective configuration per application, or why it could not be built
     */
    EffectiveConfigurationResult execute(ShowEffectiveConfigurationCommand command);
}
