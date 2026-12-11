package de.kimmlingen.dddlens.application.rolemodel.port.in;

import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import java.util.Objects;

/**
 * Output of {@link BuildArchitectureModelUseCase}.
 *
 * @param model         the architecture model
 * @param configuration the configuration it was built with
 */
public record BuildModelResult(ArchitectureModel model, DddlensConfiguration configuration) {

    /**
     * Validates the components.
     *
     * @param model         the model
     * @param configuration the configuration
     */
    public BuildModelResult {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(configuration, "configuration");
    }
}
