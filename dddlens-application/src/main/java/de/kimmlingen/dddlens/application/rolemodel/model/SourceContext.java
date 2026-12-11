package de.kimmlingen.dddlens.application.rolemodel.model;

import java.util.Objects;

/**
 * Input of role and relation sources.
 *
 * @param configuration project configuration
 * @param inventory     types of the analysed application
 * @param input         class input (e.g. for reading resources such as changelogs)
 */
public record SourceContext(DddlensConfiguration configuration, TypeInventory inventory, AnalysisInput input) {

    /**
     * Validates the components.
     *
     * @param configuration configuration
     * @param inventory     inventory
     * @param input         class input
     */
    public SourceContext {
        Objects.requireNonNull(configuration, "configuration");
        Objects.requireNonNull(inventory, "inventory");
        Objects.requireNonNull(input, "input");
    }
}
