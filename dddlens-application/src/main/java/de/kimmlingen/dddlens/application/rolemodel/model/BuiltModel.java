package de.kimmlingen.dddlens.application.rolemodel.model;

import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import java.util.Objects;

/**
 * An architecture model together with the configuration it was built with.
 *
 * @param model         the architecture model
 * @param configuration the configuration it was built with
 */
public record BuiltModel(ArchitectureModel model, DddlensConfiguration configuration) {

    /**
     * Validates the components.
     *
     * @param model         the model
     * @param configuration the configuration
     */
    public BuiltModel {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(configuration, "configuration");
    }
}
